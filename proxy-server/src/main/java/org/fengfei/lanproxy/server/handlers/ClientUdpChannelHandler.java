package org.fengfei.lanproxy.server.handlers;

import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;

import org.fengfei.lanproxy.protocol.ProxyMessage;
import org.fengfei.lanproxy.protocol.UdpMessageCodec;
import org.fengfei.lanproxy.server.ProxyChannelManager;
import org.fengfei.lanproxy.server.UdpClientRegistration;
import org.fengfei.lanproxy.server.UdpClientRegistration.Endpoint;
import org.fengfei.lanproxy.server.UdpPortManager;
import org.fengfei.lanproxy.server.UdpSessionManager;
import org.fengfei.lanproxy.server.UdpSessionManager.SessionInfo;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.fengfei.lanproxy.server.config.ProxyConfig.UdpMapping;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;
import io.netty.util.concurrent.ScheduledFuture;

public class ClientUdpChannelHandler extends SimpleChannelInboundHandler<DatagramPacket> {
    private static final byte[] EMPTY = new byte[0];
    private ScheduledFuture<?> cleanup;

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        cleanup = ctx.executor().scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                UdpSessionManager.expireIdleSessions();
            }
        }, 5, 5, TimeUnit.SECONDS);
        super.channelActive(ctx);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        if (cleanup != null) {
            cleanup.cancel(false);
        }
        UdpSessionManager.clear();
        super.channelInactive(ctx);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) {
        ProxyMessage message = UdpMessageCodec.decode(packet.content());
        if (message == null) {
            return;
        }
        InetSocketAddress sender = packet.sender();
        switch (message.getType()) {
            case ProxyMessage.C_TYPE_UDP_REGISTER:
                register(ctx, message, sender);
                break;
            case ProxyMessage.P_TYPE_UDP_TRANSFER:
                forwardReply(message, sender);
                break;
            default:
                break;
        }
    }

    private void register(ChannelHandlerContext ctx, ProxyMessage message, InetSocketAddress sender) {
        String token = message.getUri();
        UdpClientRegistration registration = UdpClientRegistration.forToken(token);
        if (registration == null || message.getData().length != 0
                || !registration.register(ctx.channel(), sender, message.getSerialNumber())) {
            return;
        }
        ByteBuf ack = UdpMessageCodec.encode(ctx.alloc(), ProxyMessage.TYPE_UDP_REGISTER_ACK,
                message.getSerialNumber(), token, EMPTY);
        ctx.writeAndFlush(new DatagramPacket(ack, sender));
    }

    private void forwardReply(ProxyMessage message, InetSocketAddress sender) {
        String uri = message.getUri();
        int length = message.getData().length;
        if (uri.length() <= UdpMessageCodec.TOKEN_LENGTH || length == 0 || length > UdpMessageCodec.MAX_PAYLOAD_SIZE) {
            return;
        }
        String token = uri.substring(0, UdpMessageCodec.TOKEN_LENGTH);
        String userId = UdpMessageCodec.sessionId(uri, token);
        UdpClientRegistration registration = UdpClientRegistration.forToken(token);
        Endpoint endpoint = registration == null ? null : registration.getEndpoint();
        if (userId == null || endpoint == null || !endpoint.address.equals(sender)) {
            return;
        }
        SessionInfo session = UdpSessionManager.getByUserId(userId, registration);
        if (session == null) {
            return;
        }
        UdpMapping mapping = ProxyConfig.getInstance().getUdpMapping(session.inetPort);
        if (mapping == null || !session.lanInfo.equals(mapping.lanInfo)
                || registration != UdpClientRegistration.forControlChannel(ProxyChannelManager.getCmdChannel(mapping.clientKey))) {
            return;
        }
        Channel userChannel = UdpPortManager.getUserDatagramChannel(session.inetPort);
        if (userChannel != null && userChannel.isActive()) {
            userChannel.writeAndFlush(new DatagramPacket(Unpooled.wrappedBuffer(message.getData()), session.userAddress));
        }
    }
}
