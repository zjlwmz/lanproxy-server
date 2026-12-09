package org.fengfei.lanproxy.server.handlers;

import java.net.BindException;
import java.net.InetSocketAddress;

import org.fengfei.lanproxy.protocol.ProxyMessage;
import org.fengfei.lanproxy.server.ProxyChannelManager;
import org.fengfei.lanproxy.server.UdpPortManager;
import org.fengfei.lanproxy.server.UdpSessionManager;
import org.fengfei.lanproxy.server.UdpSessionManager.SessionInfo;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;

/**
 * Server 端：监听 UDP 用户端口（inetPort），接收外网用户发来的 UDP 包，
 * 通过 Client UDP 数据通道转发给内网 Client。
 * UDP 会话用 (inetPort + 用户源地址) 作为 key，自动创建 / 复用。
 */
public class UserUdpChannelHandler extends SimpleChannelInboundHandler<DatagramPacket> {

    private static Logger logger = LoggerFactory.getLogger(UserUdpChannelHandler.class);

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) throws Exception {
        InetSocketAddress sender = packet.sender(); // 外网用户地址
        if (sender == null) {
            logger.warn("UDP packet sender is null");
            return;
        }

        InetSocketAddress localAddr = (InetSocketAddress) ctx.channel().localAddress();
        int inetPort = localAddr.getPort();

        // 查 clientKey + lanInfo
        String lanInfo = ProxyConfig.getInstance().getLanInfo(inetPort);
        if (lanInfo == null) {
            logger.warn("no lanInfo configured for inetPort {}", inetPort);
            return;
        }

        // ClientKey 来自哪个 Client 绑定了这个 inetPort
        // 注意：inetPort → clientKey 的关系通过 ProxyChannelManager 的 portCmdChannelMapping 反查
        Channel cmdChannel = ProxyChannelManager.getCmdChannel(inetPort);
        String clientKey = cmdChannel == null ? null : cmdChannel.attr(org.fengfei.lanproxy.protocol.Constants.CLIENT_KEY).get();
        if (clientKey == null) {
            logger.debug("no TCP cmdChannel yet for inetPort {}, try lanInfo fallback", inetPort);
            // 还可以从 ProxyConfig.getClients() 遍历找到对应 inetPort 的 Client
            clientKey = findClientKeyByInetPort(inetPort);
        }
        if (clientKey == null) {
            logger.warn("no clientKey for inetPort {}, drop UDP packet", inetPort);
            return;
        }

        // 确保 Client UDP 数据通道存在
        Channel clientUdpChannel = ProxyChannelManager.getUdpChannel(clientKey);
        if (clientUdpChannel == null) {
            logger.warn("no client UDP channel for clientKey {}, drop UDP packet", clientKey);
            return;
        }

        String sessionKey = UdpSessionManager.sessionKey(inetPort, sender);
        SessionInfo session = UdpSessionManager.get(sessionKey);

        byte[] payload = new byte[packet.content().readableBytes()];
        packet.content().readBytes(payload);

        if (session == null) {
            // 新建会话，同时通知 Client 建立后端 UDP
            session = UdpSessionManager.getOrCreate(sessionKey, inetPort, sender, clientKey, lanInfo);

            // 发送 TYPE_UDP_CONNECT：data = lanInfoBytes
            ProxyMessage connect = new ProxyMessage();
            connect.setType(ProxyMessage.TYPE_UDP_CONNECT);
            connect.setSerialNumber(System.nanoTime());
            connect.setUri(session.userId);
            connect.setData(lanInfo.getBytes("UTF-8"));
            writeUdpMessage(clientUdpChannel, connect);
        }

        // 发送 P_TYPE_UDP_TRANSFER（User → Server → Client）
        ProxyMessage transfer = new ProxyMessage();
        transfer.setType(ProxyMessage.P_TYPE_UDP_TRANSFER);
        transfer.setSerialNumber(System.nanoTime());
        transfer.setUri(session.userId + "@U2C"); // User→Server→Client
        transfer.setData(payload);
        writeUdpMessage(clientUdpChannel, transfer);
    }

    /** 遍历 Client 列表找到 inetPort 对应的 clientKey */
    private String findClientKeyByInetPort(int inetPort) {
        for (ProxyConfig.Client c : ProxyConfig.getInstance().getClients()) {
            for (ProxyConfig.ClientProxyMapping m : c.getProxyMappings()) {
                if (inetPort == m.getInetPort()) {
                    return c.getClientKey();
                }
            }
        }
        return null;
    }

    /** 直接把 ProxyMessage 编码后通过 Client UDP DatagramChannel 发出去 */
    private void writeUdpMessage(Channel clientUdpChannel, ProxyMessage msg) {
        if (!clientUdpChannel.isActive()) {
            return;
        }
        try {
            // 从 attr 里找到 clientKey → 拿到 Client 的 UDP sender 地址
            String clientKey = clientUdpChannel.attr(org.fengfei.lanproxy.protocol.Constants.UDP_CHANNEL_CLIENT_KEY).get();
            InetSocketAddress targetAddr = null;
            if (clientKey != null) {
                targetAddr = ProxyChannelManager.getClientUdpAddress(clientKey);
            }
            if (targetAddr == null) {
                logger.warn("writeUdpMessage: no client UDP address, drop");
                return;
            }

            byte[] uriBytes = msg.getUri() == null ? new byte[0] : msg.getUri().getBytes("UTF-8");
            byte[] dataBytes = msg.getData() == null ? new byte[0] : msg.getData();
            int bodyLen = 1 + 8 + 1 + uriBytes.length + dataBytes.length;

            io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer(4 + bodyLen);
            buf.writeInt(bodyLen);
            buf.writeByte(msg.getType());
            buf.writeLong(msg.getSerialNumber());
            buf.writeByte((byte) uriBytes.length);
            buf.writeBytes(uriBytes);
            buf.writeBytes(dataBytes);

            clientUdpChannel.writeAndFlush(new io.netty.channel.socket.DatagramPacket(buf, targetAddr));
        } catch (Exception e) {
            logger.warn("writeUdpMessage error", e);
        }
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        UdpPortManager.put(((InetSocketAddress) ctx.channel().localAddress()).getPort(), ctx.channel());
        logger.info("UDP user port active: {}", ctx.channel().localAddress());
        super.channelActive(ctx);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        int port = ((InetSocketAddress) ctx.channel().localAddress()).getPort();
        UdpPortManager.remove(port);
        logger.info("UDP user port inactive: {}", ctx.channel().localAddress());
        super.channelInactive(ctx);
    }
}
