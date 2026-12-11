package org.fengfei.lanproxy.server;

import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.util.AttributeKey;

/** UDP registrations belong to a single authenticated TCP control connection. */
public final class UdpClientRegistration {
    private static final long ENDPOINT_TIMEOUT = TimeUnit.SECONDS.toNanos(40);
    private static final AttributeKey<UdpClientRegistration> REGISTRATION =
            AttributeKey.newInstance("udp_registration");
    private static final ConcurrentMap<String, UdpClientRegistration> BY_TOKEN =
            new ConcurrentHashMap<String, UdpClientRegistration>();

    public final String token = UUID.randomUUID().toString();
    private final Channel controlChannel;
    private volatile Endpoint endpoint;

    private UdpClientRegistration(Channel controlChannel) {
        this.controlChannel = controlChannel;
    }

    public static String issue(final Channel controlChannel) {
        final UdpClientRegistration registration = new UdpClientRegistration(controlChannel);
        controlChannel.attr(REGISTRATION).set(registration);
        BY_TOKEN.put(registration.token, registration);
        controlChannel.closeFuture().addListener(new ChannelFutureListener() {
            @Override
            public void operationComplete(ChannelFuture future) {
                BY_TOKEN.remove(registration.token, registration);
            }
        });
        return registration.token;
    }

    public static UdpClientRegistration forControlChannel(Channel controlChannel) {
        return controlChannel == null ? null : controlChannel.attr(REGISTRATION).get();
    }

    public static UdpClientRegistration forToken(String token) {
        return BY_TOKEN.get(token);
    }

    public synchronized boolean register(Channel channel, InetSocketAddress sender, long serial) {
        if (!controlChannel.isActive() || sender == null
                || (endpoint != null && serial - endpoint.serial <= 0)) {
            return false;
        }
        endpoint = new Endpoint(channel, sender, serial);
        return true;
    }

    public Endpoint getEndpoint() {
        Endpoint current = endpoint;
        if (current == null || !controlChannel.isActive() || !current.channel.isActive()
                || System.nanoTime() - current.registeredAt >= ENDPOINT_TIMEOUT) {
            return null;
        }
        return current;
    }

    public static final class Endpoint {
        public final Channel channel;
        public final InetSocketAddress address;
        private final long serial;
        private final long registeredAt = System.nanoTime();

        private Endpoint(Channel channel, InetSocketAddress address, long serial) {
            this.channel = channel;
            this.address = address;
            this.serial = serial;
        }
    }
}
