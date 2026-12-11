package org.fengfei.lanproxy.server.config.web;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.fengfei.lanproxy.common.container.Container;
import org.fengfei.lanproxy.server.ProxyServerContainer;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.fengfei.lanproxy.server.config.web.routes.RouteConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.stream.ChunkedWriteHandler;

public class WebConfigContainer implements Container {

    private static Logger logger = LoggerFactory.getLogger(WebConfigContainer.class);

    private NioEventLoopGroup serverWorkerGroup;

    private NioEventLoopGroup serverBossGroup;

    private final ProxyServerContainer proxyServer;

    private final ThreadPoolExecutor portChecks = checkExecutor("port-status", 1, 4);
    private final ThreadPoolExecutor tunnelChecks = checkExecutor("tunnel-check", 2, 2);

    private static ThreadPoolExecutor checkExecutor(final String name, int threads, int queueSize) {
        return new ThreadPoolExecutor(threads, threads, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(queueSize),
                new ThreadFactory() {
                    @Override
                    public Thread newThread(Runnable task) {
                        return new Thread(task, name);
                    }
                });
    }

    public WebConfigContainer(ProxyServerContainer proxyServer) {
        this.proxyServer = proxyServer;

        // 配置管理，并发处理很小，使用单线程处理网络事件
        serverBossGroup = new NioEventLoopGroup(1);
        serverWorkerGroup = new NioEventLoopGroup(1);

    }

    @Override
    public void start() {
        RouteConfig.init(proxyServer);
        ServerBootstrap httpServerBootstrap = new ServerBootstrap();
        httpServerBootstrap.group(serverBossGroup, serverWorkerGroup).channel(NioServerSocketChannel.class)
                .childHandler(new ChannelInitializer<SocketChannel>() {

                    @Override
                    public void initChannel(SocketChannel ch) throws Exception {
                        ChannelPipeline pipeline = ch.pipeline();

                        pipeline.addLast(new HttpServerCodec());
                        pipeline.addLast(new HttpObjectAggregator(64 * 1024));
                        pipeline.addLast(new ChunkedWriteHandler());
                        pipeline.addLast(new HttpRequestHandler(portChecks, tunnelChecks));
                    }
                });

        try {
            httpServerBootstrap.bind(ProxyConfig.getInstance().getConfigServerBind(),
                    ProxyConfig.getInstance().getConfigServerPort()).get();
            logger.info("http server start on port " + ProxyConfig.getInstance().getConfigServerPort());
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }

    }

    @Override
    public void stop() {
        portChecks.shutdown();
        tunnelChecks.shutdown();
        serverBossGroup.shutdownGracefully();
        serverWorkerGroup.shutdownGracefully();
    }

}
