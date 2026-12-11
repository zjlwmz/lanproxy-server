package org.fengfei.lanproxy.server;

import java.net.BindException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;

import org.fengfei.lanproxy.common.Config;
import org.fengfei.lanproxy.common.container.Container;
import org.fengfei.lanproxy.common.container.ContainerHelper;
import org.fengfei.lanproxy.protocol.IdleCheckHandler;
import org.fengfei.lanproxy.protocol.ProxyMessageDecoder;
import org.fengfei.lanproxy.protocol.ProxyMessageEncoder;
import org.fengfei.lanproxy.protocol.UdpMessageCodec;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.fengfei.lanproxy.server.config.ProxyConfig.ConfigChangedListener;
import org.fengfei.lanproxy.server.config.web.WebConfigContainer;
import org.fengfei.lanproxy.server.handlers.ClientUdpChannelHandler;
import org.fengfei.lanproxy.server.handlers.ServerChannelHandler;
import org.fengfei.lanproxy.server.handlers.UserChannelHandler;
import org.fengfei.lanproxy.server.handlers.UserUdpChannelHandler;
import org.fengfei.lanproxy.server.metrics.handler.BytesMetricsHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.netty.bootstrap.AbstractBootstrap;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.FixedRecvByteBufAllocator;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.ssl.SslHandler;

public class ProxyServerContainer implements Container, ConfigChangedListener {

    /**
     * max packet is 2M.
     */
    private static final int MAX_FRAME_LENGTH = 2 * 1024 * 1024;

    private static final int LENGTH_FIELD_OFFSET = 0;

    private static final int LENGTH_FIELD_LENGTH = 4;

    private static final int INITIAL_BYTES_TO_STRIP = 0;

    private static final int LENGTH_ADJUSTMENT = 0;

    private static Logger logger = LoggerFactory.getLogger(ProxyServerContainer.class);

    private NioEventLoopGroup serverWorkerGroup;

    private NioEventLoopGroup serverBossGroup;

    // Reconciled under the ProxyConfig monitor so status reads see completed updates.
    private final Map<Integer, Channel> tcpListeners = new HashMap<>();
    private final Map<Integer, ListenerState> tcpFailures = new HashMap<>();
    private final Map<Integer, ListenerState> udpFailures = new HashMap<>();

    public enum ListenerState {
        LISTENING, NOT_LISTENING, PORT_IN_USE, BIND_FAILED
    }

    public ProxyServerContainer() {

        // One event loop accepts connections for all TCP listeners; workers handle forwarding.
        serverBossGroup = new NioEventLoopGroup(1);
        serverWorkerGroup = new NioEventLoopGroup();

        ProxyConfig.getInstance().addConfigChangedListener(this);
    }

    @Override
    public void start() {
        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(serverBossGroup, serverWorkerGroup).channel(NioServerSocketChannel.class).childHandler(new ChannelInitializer<SocketChannel>() {

            @Override
            public void initChannel(SocketChannel ch) throws Exception {
                ch.pipeline().addLast(new ProxyMessageDecoder(MAX_FRAME_LENGTH, LENGTH_FIELD_OFFSET, LENGTH_FIELD_LENGTH, LENGTH_ADJUSTMENT, INITIAL_BYTES_TO_STRIP));
                ch.pipeline().addLast(new ProxyMessageEncoder());
                ch.pipeline().addLast(new IdleCheckHandler(IdleCheckHandler.READ_IDLE_TIME, IdleCheckHandler.WRITE_IDLE_TIME, 0));
                ch.pipeline().addLast(new ServerChannelHandler());
            }
        });

        try {
            bootstrap.bind(ProxyConfig.getInstance().getServerBind(), ProxyConfig.getInstance().getServerPort()).get();
            logger.info("proxy server start on port " + ProxyConfig.getInstance().getServerPort());
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }

        if (Config.getInstance().getBooleanValue("server.ssl.enable", false)) {
            String host = Config.getInstance().getStringValue("server.ssl.bind", "0.0.0.0");
            int port = Config.getInstance().getIntValue("server.ssl.port");
            initializeSSLTCPTransport(host, port, new SslContextCreator().initSSLContext());
        }

        // 新增：UDP 数据通道端口（Client 注册 + 双向转发）
        startUdpChannelPort();
        onChanged();
    }

    private void initializeSSLTCPTransport(String host, int port, final SSLContext sslContext) {
        ServerBootstrap b = new ServerBootstrap();
        b.group(serverBossGroup, serverWorkerGroup).channel(NioServerSocketChannel.class).childHandler(new ChannelInitializer<SocketChannel>() {

            @Override
            public void initChannel(SocketChannel ch) throws Exception {
                ChannelPipeline pipeline = ch.pipeline();
                try {
                    pipeline.addLast("ssl", createSslHandler(sslContext, Config.getInstance().getBooleanValue("server.ssl.needsClientAuth", false)));
                    ch.pipeline().addLast(new ProxyMessageDecoder(MAX_FRAME_LENGTH, LENGTH_FIELD_OFFSET, LENGTH_FIELD_LENGTH, LENGTH_ADJUSTMENT, INITIAL_BYTES_TO_STRIP));
                    ch.pipeline().addLast(new ProxyMessageEncoder());
                    ch.pipeline().addLast(new IdleCheckHandler(IdleCheckHandler.READ_IDLE_TIME, IdleCheckHandler.WRITE_IDLE_TIME, 0));
                    ch.pipeline().addLast(new ServerChannelHandler());
                } catch (Throwable th) {
                    logger.error("Severe error during pipeline creation", th);
                    throw th;
                }
            }
        });
        try {

            // Bind and start to accept incoming connections.
            ChannelFuture f = b.bind(host, port);
            f.sync();
            logger.info("proxy ssl server start on port {}", port);
        } catch (InterruptedException ex) {
            logger.error("An interruptedException was caught while initializing server", ex);
        }
    }

    /** 只 bind TCP 协议的用户端口 */
    private void startUserPort() {
        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(serverBossGroup, serverWorkerGroup).channel(NioServerSocketChannel.class).childHandler(new ChannelInitializer<SocketChannel>() {

            @Override
            public void initChannel(SocketChannel ch) throws Exception {
                ch.pipeline().addFirst(new BytesMetricsHandler());
                ch.pipeline().addLast(new UserChannelHandler());
            }
        });

        Set<Integer> ports = new HashSet<>(ProxyConfig.getInstance().getUserPortsByProtocol("tcp"));
        Iterator<Map.Entry<Integer, Channel>> existing = tcpListeners.entrySet().iterator();
        while (existing.hasNext()) {
            Map.Entry<Integer, Channel> listener = existing.next();
            if (!ports.contains(listener.getKey()) || !listener.getValue().isActive()) {
                listener.getValue().close().syncUninterruptibly();
                existing.remove();
            }
        }

        tcpFailures.keySet().retainAll(ports);
        for (Integer port : ports) {
            if (port != null && !tcpListeners.containsKey(port)) {
                Channel channel = bindTunnel(bootstrap, port, "TCP", tcpFailures);
                if (channel != null) {
                    tcpListeners.put(port, channel);
                }
            }
        }
    }

    /** bind UDP 数据通道端口：Client 连上来注册自己，之后双向转发 UDP ProxyMessage */
    private void startUdpChannelPort() {
        int udpChannelPort = Config.getInstance().getIntValue("server.udp.port",
                ProxyConfig.getInstance().getServerPort() + 10000);
        String bindHost = Config.getInstance().getStringValue("server.udp.bind",
                ProxyConfig.getInstance().getServerBind());

        try {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(serverWorkerGroup)
                    .channel(NioDatagramChannel.class)
                    .option(ChannelOption.RCVBUF_ALLOCATOR,
                            new FixedRecvByteBufAllocator(UdpMessageCodec.RECEIVE_BUFFER_SIZE))
                    .option(ChannelOption.SO_RCVBUF, UdpMessageCodec.RECEIVE_BUFFER_SIZE)
                    .option(ChannelOption.SO_SNDBUF, 65536)
                    .handler(new ChannelInitializer<DatagramChannel>() {
                        @Override
                        protected void initChannel(DatagramChannel ch) {
                            ch.pipeline().addLast(new ClientUdpChannelHandler());
                        }
                    });
            ChannelFuture f = bootstrap.bind(bindHost, udpChannelPort).sync();
            logger.info("bind UDP data channel on {}:{}", bindHost, udpChannelPort);
        } catch (Exception e) {
            logger.warn("bind UDP data channel port failed (UDP support disabled), {}", e.getMessage());
        }
    }

    /** bind 所有 protocol="udp" 的 inetPort */
    private void startUdpUserPorts() {
        List<Integer> udpPorts = ProxyConfig.getInstance().getUserPortsByProtocol("udp");
        UdpPortManager.closeRemovedPorts(udpPorts);
        udpFailures.keySet().retainAll(udpPorts);
        Bootstrap bootstrap = new Bootstrap();
        bootstrap.group(serverWorkerGroup)
                .channel(NioDatagramChannel.class)
                .option(ChannelOption.RCVBUF_ALLOCATOR,
                        new FixedRecvByteBufAllocator(UdpMessageCodec.RECEIVE_BUFFER_SIZE))
                .option(ChannelOption.SO_RCVBUF, UdpMessageCodec.RECEIVE_BUFFER_SIZE)
                .option(ChannelOption.SO_SNDBUF, 65536)
                .handler(new ChannelInitializer<DatagramChannel>() {
                    @Override
                    protected void initChannel(DatagramChannel ch) {
                        ch.pipeline().addLast(new UserUdpChannelHandler());
                    }
                });
        for (Integer port : udpPorts) {
            if (port == null) {
                continue;
            }
            Channel current = UdpPortManager.getUserDatagramChannel(port);
            if (current != null && current.isActive()) {
                continue;
            }
            Channel channel = bindTunnel(bootstrap, port, "UDP", udpFailures);
            if (channel != null) {
                UdpPortManager.put(port, channel);
            }
        }
    }

    private Channel bindTunnel(AbstractBootstrap<?, ?> bootstrap, int port, String protocol,
            Map<Integer, ListenerState> failures) {
        if (port < 1 || port > 65535) {
            failures.put(port, ListenerState.BIND_FAILED);
            return null;
        }
        Throwable cause;
        try {
            ChannelFuture bind = bootstrap.bind(port).awaitUninterruptibly();
            if (bind.isSuccess()) {
                failures.remove(port);
                logger.info("bind {} user port {}", protocol, port);
                return bind.channel();
            }
            cause = bind.cause();
        } catch (RuntimeException e) {
            cause = e;
        }
        failures.put(port, cause instanceof BindException ? ListenerState.PORT_IN_USE : ListenerState.BIND_FAILED);
        logger.warn("bind " + protocol + " user port " + port + " failed", cause);
        return null;
    }

    public ListenerState getListenerState(Integer port, boolean udp) {
        if (port == null) {
            return ListenerState.NOT_LISTENING;
        }
        synchronized (ProxyConfig.getInstance()) {
            Channel channel = udp ? UdpPortManager.getUserDatagramChannel(port) : tcpListeners.get(port);
            if (channel != null && channel.isActive()) {
                return ListenerState.LISTENING;
            }
            ListenerState failure = (udp ? udpFailures : tcpFailures).get(port);
            return failure == null ? ListenerState.NOT_LISTENING : failure;
        }
    }

    @Override
    public void onChanged() {
        synchronized (ProxyConfig.getInstance()) {
            startUserPort();
            startUdpUserPorts();
        }
    }

    @Override
    public void stop() {
        serverBossGroup.shutdownGracefully();
        serverWorkerGroup.shutdownGracefully();
    }

    private ChannelHandler createSslHandler(SSLContext sslContext, boolean needsClientAuth) {
        SSLEngine sslEngine = sslContext.createSSLEngine();
        sslEngine.setUseClientMode(false);
        if (needsClientAuth) {
            sslEngine.setNeedClientAuth(true);
        }

        return new SslHandler(sslEngine);
    }

    public static void main(String[] args) {
        ProxyServerContainer proxyServer = new ProxyServerContainer();
        ContainerHelper.start(Arrays.asList(new Container[] { proxyServer, new WebConfigContainer(proxyServer) }));
    }

}
