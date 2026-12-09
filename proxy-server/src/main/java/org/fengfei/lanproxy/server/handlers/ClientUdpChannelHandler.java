package org.fengfei.lanproxy.server.handlers;

import java.net.InetSocketAddress;

import org.fengfei.lanproxy.protocol.ProxyMessage;
import org.fengfei.lanproxy.server.ProxyChannelManager;
import org.fengfei.lanproxy.server.UdpSessionManager;
import org.fengfei.lanproxy.server.UdpSessionManager.SessionInfo;
import org.fengfei.lanproxy.server.UdpPortManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.socket.DatagramPacket;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.handler.codec.MessageToByteEncoder;
import io.netty.channel.SimpleChannelInboundHandler;

/**
 * Server 端：处理 Client 发来的 UDP 数据通道消息。
 * 收到的 DatagramPacket 里装的是 ProxyMessageEncoder 编码过的 ProxyMessage。
 * 负责：
 *   1. C_TYPE_UDP_REGISTER → 把 DatagramChannel 注册到 clientKey
 *   2. P_TYPE_UDP_TRANSFER（Client→Server→User）→ 还原 userAddress + payload，写回用户 UDP 端口
 */
public class ClientUdpChannelHandler extends SimpleChannelInboundHandler<DatagramPacket> {

    private static Logger logger = LoggerFactory.getLogger(ClientUdpChannelHandler.class);

    private static final int HEADER_SIZE = 4;
    private static final int TYPE_SIZE = 1;
    private static final int SERIAL_NUMBER_SIZE = 8;
    private static final int URI_LENGTH_SIZE = 1;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) throws Exception {
        InetSocketAddress sender = packet.sender();
        ProxyMessage msg = decodeProxyMessage(packet.content());
        if (msg == null) {
            logger.warn("fail to decode proxy message from datagram");
            return;
        }

        // 每次收到 Client 的 UDP 包都刷新其 sender 地址
        String clientKey = ctx.channel().attr(org.fengfei.lanproxy.protocol.Constants.UDP_CHANNEL_CLIENT_KEY).get();
        if (clientKey != null && sender != null) {
            ProxyChannelManager.refreshClientUdpAddress(clientKey, sender);
        }

        switch (msg.getType()) {
            case ProxyMessage.C_TYPE_UDP_REGISTER:
                handleUdpRegister(ctx, msg, sender);
                break;
            case ProxyMessage.P_TYPE_UDP_TRANSFER:
                handleUdpTransfer(ctx, msg);
                break;
            default:
                logger.debug("ignore udp message type {}", msg.getType());
                break;
        }
    }

    /** Client 注册 UDP 数据通道 */
    private void handleUdpRegister(ChannelHandlerContext ctx, ProxyMessage msg, InetSocketAddress sender) {
        String clientKey = msg.getUri();
        if (clientKey == null || clientKey.isEmpty()) {
            logger.warn("UDP_REGISTER: clientKey empty");
            return;
        }
        ProxyChannelManager.addUdpChannel(clientKey, ctx.channel(), sender);

        // 回复 ACK（空数据即可）
        ProxyMessage ack = new ProxyMessage();
        ack.setSerialNumber(msg.getSerialNumber());
        ack.setType(ProxyMessage.TYPE_HEARTBEAT); // 复用 HEARTBEAT 作 ACK 也可以
        ack.setUri(clientKey);
        ack.setData(new byte[0]);
        writeProxyMessageToDatagram(ctx, ack, sender);
    }

    /**
     * Client → Server → User 的 UDP 数据回传。
     * msg.data 里前 4 字节是 userId bytes（或者解析 session），
     * 然后是 payload。
     * 这里用更简单的约定：msg.uri = "userId@C2U"
     */
    private void handleUdpTransfer(ChannelHandlerContext ctx, ProxyMessage msg) {
        String uri = msg.getUri(); // userId@C2U
        if (uri == null || !uri.endsWith("@C2U")) {
            logger.warn("UDP_TRANSFER invalid uri {}", uri);
            return;
        }

        String userId = uri.substring(0, uri.length() - 4); // 去掉 "@C2U"

        // 从 UdpSessionManager 找到对应的 Session（含 inetPort + userAddress）
        // SessionInfo 存在 Server 端：我们需要一个反向映射 userId → SessionInfo
        // 让 UdpSessionManager 同时维护这个索引
        SessionInfo session = UdpSessionManager.getByUserId(userId);
        if (session == null) {
            logger.warn("UDP_TRANSFER session not found for userId {}", userId);
            return;
        }

        byte[] payload = msg.getData();
        if (payload == null || payload.length == 0) {
            return;
        }

        // 写到用户 UDP 端口（bind 在 inetPort 的 DatagramChannel）
        Channel userUdpChannel = UdpPortManager.getUserDatagramChannel(session.inetPort);
        if (userUdpChannel == null || !userUdpChannel.isActive()) {
            logger.warn("UDP_TRANSFER no user UDP channel for inetPort {}", session.inetPort);
            return;
        }

        userUdpChannel.writeAndFlush(new DatagramPacket(
                Unpooled.copiedBuffer(payload), session.userAddress));
    }

    /** 手动把 ProxyMessage 编码进 DatagramPacket 发出去（发给某个已知 clientKey 对应的 Client） */
    public static void writeProxyMessageToDatagram(ChannelHandlerContext ctx, ProxyMessage msg, InetSocketAddress targetAddr) {
        if (targetAddr == null) {
            logger.warn("writeProxyMessageToDatagram: no target address");
            return;
        }
        ByteBuf buf = Unpooled.buffer();
        buf.writeInt(TYPE_SIZE + SERIAL_NUMBER_SIZE + URI_LENGTH_SIZE
                + (msg.getUri() == null ? 0 : msg.getUri().length())
                + (msg.getData() == null ? 0 : msg.getData().length));
        buf.writeByte(msg.getType());
        buf.writeLong(msg.getSerialNumber());
        byte[] uriBytes = msg.getUri() == null ? new byte[0] : msg.getUri().getBytes();
        buf.writeByte((byte) uriBytes.length);
        buf.writeBytes(uriBytes);
        if (msg.getData() != null) {
            buf.writeBytes(msg.getData());
        }
        ctx.writeAndFlush(new DatagramPacket(buf, targetAddr));
    }

    /** 手动解析 ProxyMessage（DatagramPacket.content() 已经带了长度字段） */
    public static ProxyMessage decodeProxyMessage(ByteBuf in) {
        try {
            if (in.readableBytes() < HEADER_SIZE) {
                return null;
            }
            int frameLength = in.readInt();
            if (in.readableBytes() < frameLength) {
                return null;
            }
            ProxyMessage msg = new ProxyMessage();
            msg.setType(in.readByte());
            msg.setSerialNumber(in.readLong());
            int uriLen = in.readByte() & 0xFF;
            byte[] uriBytes = new byte[uriLen];
            in.readBytes(uriBytes);
            msg.setUri(new String(uriBytes));
            int dataLen = frameLength - TYPE_SIZE - SERIAL_NUMBER_SIZE - URI_LENGTH_SIZE - uriLen;
            if (dataLen > 0) {
                byte[] data = new byte[dataLen];
                in.readBytes(data);
                msg.setData(data);
            } else {
                msg.setData(new byte[0]);
            }
            return msg;
        } catch (Exception e) {
            logger.warn("decodeProxyMessage error", e);
            return null;
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        // UDP DatagramChannel 没有真正的"断开"，但 bind 在一个端口上不应该出现 inactive，
        // 如果真出现说明端口被关了，这里做一下清理。
        ProxyChannelManager.removeUdpChannel(ctx.channel());
        super.channelInactive(ctx);
    }
}
