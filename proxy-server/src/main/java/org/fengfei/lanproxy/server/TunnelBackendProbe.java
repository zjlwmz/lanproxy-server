package org.fengfei.lanproxy.server;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.fengfei.lanproxy.protocol.ProxyMessage;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;

/** Runs a connection-only check via the existing TCP client handshake. */
public final class TunnelBackendProbe {

    public enum Result {
        REACHABLE, UNREACHABLE, TIMEOUT, OFFLINE, ERROR
    }

    private static final String PREFIX = "~";
    private static final AtomicLong sequence = new AtomicLong();
    private static final ConcurrentMap<String, Pending> pending = new ConcurrentHashMap<>();

    private TunnelBackendProbe() {
    }

    public static Result check(Channel control, String clientKey, String target) {
        if (control == null || !control.isActive()) {
            return Result.OFFLINE;
        }

        String id = PREFIX + Long.toString(sequence.incrementAndGet(), 36);
        // The client returns id@clientKey in the existing one-byte URI field.
        if ((id + "@" + clientKey).getBytes().length > Byte.MAX_VALUE) {
            return Result.ERROR;
        }

        final Pending probe = new Pending(control);
        pending.put(id, probe);
        ChannelFutureListener disconnected = new ChannelFutureListener() {
            @Override
            public void operationComplete(ChannelFuture future) {
                probe.finish(Result.OFFLINE);
            }
        };
        control.closeFuture().addListener(disconnected);
        try {
            ProxyMessage connect = new ProxyMessage();
            connect.setType(ProxyMessage.TYPE_CONNECT);
            connect.setUri(id);
            connect.setData(target.getBytes());
            control.writeAndFlush(connect).addListener(new ChannelFutureListener() {
                @Override
                public void operationComplete(ChannelFuture future) {
                    if (!future.isSuccess()) {
                        probe.finish(future.channel().isActive() ? Result.ERROR : Result.OFFLINE);
                    }
                }
            });
            return probe.completed.await(4, TimeUnit.SECONDS) ? probe.result.get() : Result.TIMEOUT;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.ERROR;
        } finally {
            pending.remove(id, probe);
            control.closeFuture().removeListener(disconnected);
        }
    }

    public static boolean isProbeId(String id) {
        return id != null && id.startsWith(PREFIX);
    }

    public static void complete(Channel control, String id, Result result) {
        Pending probe = pending.get(id);
        if (probe != null && probe.control == control) {
            probe.finish(result);
        }
    }

    private static final class Pending {
        private final Channel control;
        private final CountDownLatch completed = new CountDownLatch(1);
        private final AtomicReference<Result> result = new AtomicReference<>();

        private Pending(Channel control) {
            this.control = control;
        }

        private void finish(Result state) {
            if (result.compareAndSet(null, state)) {
                completed.countDown();
            }
        }
    }
}
