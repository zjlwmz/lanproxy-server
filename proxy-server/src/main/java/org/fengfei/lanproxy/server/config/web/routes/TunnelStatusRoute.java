package org.fengfei.lanproxy.server.config.web.routes;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.fengfei.lanproxy.common.JsonUtil;
import org.fengfei.lanproxy.server.ProxyChannelManager;
import org.fengfei.lanproxy.server.ProxyServerContainer;
import org.fengfei.lanproxy.server.ProxyServerContainer.ListenerState;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.fengfei.lanproxy.server.config.ProxyConfig.Client;
import org.fengfei.lanproxy.server.config.ProxyConfig.ClientProxyMapping;
import org.fengfei.lanproxy.server.config.web.RequestHandler;
import org.fengfei.lanproxy.server.config.web.ResponseInfo;

import com.google.gson.reflect.TypeToken;

import io.netty.channel.Channel;
import io.netty.handler.codec.http.FullHttpRequest;

final class TunnelStatusRoute implements RequestHandler {

    private final ProxyServerContainer proxyServer;

    TunnelStatusRoute(ProxyServerContainer proxyServer) {
        this.proxyServer = proxyServer;
    }

    @Override
    public ResponseInfo request(FullHttpRequest request) {
        Query query = JsonUtil.json2object(request.content().toString(StandardCharsets.UTF_8),
                new TypeToken<Query>() {});
        if (query == null || query.clientKey == null || query.clientKey.trim().isEmpty()) {
            return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "Client key is required");
        }

        ProxyConfig config = ProxyConfig.getInstance();
        synchronized (config) {
            for (Client client : config.getClients()) {
                if (query.clientKey.equals(client.getClientKey())) {
                    return ResponseInfo.build(readClientStatus(client));
                }
            }
        }
        return ResponseInfo.build(ResponseInfo.CODE_API_NOT_FOUND, "Client not found");
    }

    private ClientStatus readClientStatus(Client client) {
        Channel control = ProxyChannelManager.getCmdChannel(client.getClientKey());
        List<TunnelStatus> tunnels = new ArrayList<>();
        for (ClientProxyMapping mapping : client.getProxyMappings()) {
            Integer port = mapping.getInetPort();
            boolean udp = "udp".equalsIgnoreCase(mapping.getProtocol());
            ListenerState state = proxyServer.getListenerState(port, udp);
            tunnels.add(new TunnelStatus(port, udp ? "udp" : "tcp", state));
        }
        return new ClientStatus(control != null && control.isActive(), tunnels);
    }

    private static final class Query {
        private String clientKey;
    }

    private static final class ClientStatus {
        private final boolean clientOnline;
        private final List<TunnelStatus> tunnels;

        private ClientStatus(boolean clientOnline, List<TunnelStatus> tunnels) {
            this.clientOnline = clientOnline;
            this.tunnels = tunnels;
        }
    }

    private static final class TunnelStatus {
        private final Integer port;
        private final String protocol;
        private final String status;
        private final String reason;

        private TunnelStatus(Integer port, String protocol, ListenerState state) {
            this.port = port;
            this.protocol = protocol;
            switch (state) {
                case LISTENING:
                    this.status = "listening";
                    this.reason = null;
                    break;
                case NOT_LISTENING:
                    this.status = "not_listening";
                    this.reason = null;
                    break;
                case PORT_IN_USE:
                    this.status = "bind_failed";
                    this.reason = "port_in_use";
                    break;
                default:
                    this.status = "bind_failed";
                    this.reason = "bind_error";
                    break;
            }
        }
    }
}
