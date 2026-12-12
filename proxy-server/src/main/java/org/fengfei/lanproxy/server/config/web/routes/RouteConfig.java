package org.fengfei.lanproxy.server.config.web.routes;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.fengfei.lanproxy.common.JsonUtil;
import org.fengfei.lanproxy.server.ProxyChannelManager;
import org.fengfei.lanproxy.server.ProxyServerContainer;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.fengfei.lanproxy.server.config.ProxyConfig.Client;
import org.fengfei.lanproxy.server.config.web.ApiRoute;
import org.fengfei.lanproxy.server.config.web.RequestHandler;
import org.fengfei.lanproxy.server.config.web.RequestMiddleware;
import org.fengfei.lanproxy.server.config.web.ResponseInfo;
import org.fengfei.lanproxy.server.config.web.exception.ContextException;
import org.fengfei.lanproxy.server.metrics.MetricsCollector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.reflect.TypeToken;

import io.netty.channel.Channel;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaders;

/**
 * 接口实现
 *
 * @author fengfei
 *
 */
public class RouteConfig {

    protected static final String AUTH_COOKIE_KEY = "token";

    private static Logger logger = LoggerFactory.getLogger(RouteConfig.class);

    /** 管理员不能同时在多个地方登录 */
    private static volatile String token;

    private static final class ConfigUpdate {
        private String revision;
        private List<Client> clients;
    }

    public static void init(ProxyServerContainer proxyServer) {

        ApiRoute.addMiddleware(new RequestMiddleware() {

            @Override
            public void preRequest(FullHttpRequest request) {
                String cookieHeader = request.headers().get(HttpHeaders.Names.COOKIE);
                boolean authenticated = false;
                if (cookieHeader != null) {
                    String[] cookies = cookieHeader.split(";");
                    for (String cookie : cookies) {
                        String[] cookieArr = cookie.split("=");
                        if (AUTH_COOKIE_KEY.equals(cookieArr[0].trim())) {
                            if (cookieArr.length == 2 && cookieArr[1].equals(token)) {
                                authenticated = true;
                            }
                        }
                    }
                }

                String auth = request.headers().get(HttpHeaders.Names.AUTHORIZATION);
                if (!authenticated && auth != null) {
                    String[] authArr = auth.split(" ");
                    if (authArr.length == 2 && authArr[0].equals(ProxyConfig.getInstance().getConfigAdminUsername()) && authArr[1].equals(ProxyConfig.getInstance().getConfigAdminPassword())) {
                        authenticated = true;
                    }
                }

                if (!request.getUri().equals("/login") && !authenticated) {
                    throw new ContextException(ResponseInfo.CODE_UNAUTHORIZED);
                }

                logger.info("handle request for api {}", request.getUri());
            }
        });

        // 获取配置详细信息
        ApiRoute.addRoute("/config/detail", new RequestHandler() {

            @Override
            public ResponseInfo request(FullHttpRequest request) {
                ProxyConfig config = ProxyConfig.getInstance();
                List<Client> clients;
                String revision;
                synchronized (config) {
                    clients = config.getClients();
                    revision = config.getRevision();
                }
                List<Client> snapshot = new ArrayList<>(clients.size());
                for (Client client : clients) {
                    Client data = new Client();
                    data.setName(client.getName());
                    data.setClientKey(client.getClientKey());
                    data.setProxyMappings(client.getProxyMappings());
                    Channel channel = ProxyChannelManager.getCmdChannel(client.getClientKey());
                    if (channel != null && channel.isActive()) {
                        data.setStatus(1);
                        if (channel.remoteAddress() instanceof InetSocketAddress) {
                            InetSocketAddress address = (InetSocketAddress) channel.remoteAddress();
                            data.setHostIp(address.getHostString());
                        }
                    }
                    snapshot.add(data);
                }
                return ResponseInfo.withRevision(snapshot, revision);
            }
        });

        ApiRoute.addRoute("/config/ports/status", new PortStatusRoute());
        ApiRoute.addRoute("/config/tunnels/status", new TunnelStatusRoute(proxyServer));
        ApiRoute.addRoute("/config/tunnels/check", new TunnelCheckRoute());

        // 更新配置
        ApiRoute.addRoute("/config/update", new RequestHandler() {

            @Override
            public ResponseInfo request(FullHttpRequest request) {
                ConfigUpdate update = JsonUtil.json2object(request.content().toString(StandardCharsets.UTF_8),
                        new TypeToken<ConfigUpdate>() {});
                if (update == null || update.revision == null || update.revision.isEmpty() || update.clients == null) {
                    return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "提交时必须包含配置及配置版本");
                }
                try {
                    String revision = ProxyConfig.getInstance().updateIfCurrent(update.revision, update.clients);
                    if (revision == null) {
                        return ResponseInfo.build(ResponseInfo.CODE_CONFIG_CONFLICT, "配置已更新，请读取最新配置后再保存");
                    }
                    return ResponseInfo.withRevision(null, revision);
                } catch (IllegalArgumentException ex) {
                    return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, ex.getMessage());
                } catch (IOException ex) {
                    logger.error("Could not write proxy configuration", ex);
                    return ResponseInfo.build(ResponseInfo.CODE_SYSTEM_ERROR, "保存配置失败");
                }
            }
        });

        ApiRoute.addRoute("/login", new RequestHandler() {

            @Override
            public ResponseInfo request(FullHttpRequest request) {
                byte[] buf = new byte[request.content().readableBytes()];
                request.content().readBytes(buf);
                String config = new String(buf);
                Map<String, String> loginParams = JsonUtil.json2object(config, new TypeToken<Map<String, String>>() {
                });
                if (loginParams == null) {
                    return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "Error login info");
                }

                String username = loginParams.get("username");
                String password = loginParams.get("password");
                if (username == null || password == null) {
                    return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "Error username or password");
                }

                if (username.equals(ProxyConfig.getInstance().getConfigAdminUsername()) && password.equals(ProxyConfig.getInstance().getConfigAdminPassword())) {
                    token = UUID.randomUUID().toString().replace("-", "");
                    return ResponseInfo.build(token);
                }

                return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "Error username or password");
            }
        });

        ApiRoute.addRoute("/logout", new RequestHandler() {

            @Override
            public ResponseInfo request(FullHttpRequest request) {
                token = null;
                return ResponseInfo.build(ResponseInfo.CODE_OK, "success");
            }
        });

        ApiRoute.addRoute("/metrics/get", new RequestHandler() {

            @Override
            public ResponseInfo request(FullHttpRequest request) {
                return ResponseInfo.build(MetricsCollector.getAllMetrics());
            }
        });

        ApiRoute.addRoute("/metrics/getandreset", new RequestHandler() {

            @Override
            public ResponseInfo request(FullHttpRequest request) {
                return ResponseInfo.build(MetricsCollector.getAndResetAllMetrics());
            }
        });
    }

}
