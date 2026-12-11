package org.fengfei.lanproxy.server.handlers;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import org.fengfei.lanproxy.protocol.ProxyMessage;
import org.fengfei.lanproxy.protocol.UdpMessageCodec;
import org.fengfei.lanproxy.server.ProxyChannelManager;
import org.fengfei.lanproxy.server.UdpClientRegistration;
import org.fengfei.lanproxy.server.UdpClientRegistration.Endpoint;
import org.fengfei.lanproxy.server.UdpSessionManager;
import org.fengfei.lanproxy.server.UdpSessionManager.SessionInfo;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.fengfei.lanproxy.server.config.ProxyConfig.UdpMapping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;

public class UserUdpChannelHandler extends SimpleChannelInboundHandler<DatagramPacket> {
    private static final Logger logger = LoggerFactory.getLogger(UserUdpChannelHandler.class);

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) {
        InetSocketAddress localAddress = (InetSocketAddress) ctx.channel().localAddress();
        int inetPort = localAddress.getPort();
        UdpMapping mapping = ProxyConfig.getInstance().getUdpMapping(inetPort);
        if (mapping == null || mapping.lanInfo == null || packet.sender() == null) {
            return;
        }
        UdpClientRegistration registration =
                UdpClientRegistration.forControlChannel(ProxyChannelManager.getCmdChannel(mapping.clientKey));
        Endpoint endpoint = registration == null ? null : registration.getEndpoint();
        if (endpoint == null) {
            logger.debug("UDP mapping {} has no registered client endpoint", inetPort);
            return;
        }

        ByteBuf payload = packet.content();
        byte[] route = mapping.lanInfo.getBytes(StandardCharsets.UTF_8);
        if (!payload.isReadable() || payload.readableBytes() > UdpMessageCodec.MAX_PAYLOAD_SIZE
                || route.length == 0 || route.length > UdpMessageCodec.MAX_ROUTE_SIZE) {
            logger.debug("UDP mapping {} exceeded payload or route length limit", inetPort);
            return;
        }

        SessionInfo session = UdpSessionManager.getOrCreate(inetPort, packet.sender(), registration, mapping.lanInfo);
        // Every datagram can establish the session, even when earlier datagrams were lost.
        byte[] data = new byte[1 + route.length + payload.readableBytes()];
        data[0] = (byte) route.length;
        System.arraycopy(route, 0, data, 1, route.length);
        payload.getBytes(payload.readerIndex(), data, 1 + route.length, payload.readableBytes());
        ByteBuf frame = UdpMessageCodec.encode(ctx.alloc(), ProxyMessage.P_TYPE_UDP_TRANSFER, 0,
                registration.token + "@" + session.userId, data);
        endpoint.channel.writeAndFlush(new DatagramPacket(frame, endpoint.address));
    }
}
