package org.fengfei.lanproxy.server.config.web.routes;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.fengfei.lanproxy.common.JsonUtil;
import org.fengfei.lanproxy.server.ProxyChannelManager;
import org.fengfei.lanproxy.server.TunnelBackendProbe;
import org.fengfei.lanproxy.server.TunnelBackendProbe.Result;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.fengfei.lanproxy.server.config.ProxyConfig.Client;
import org.fengfei.lanproxy.server.config.ProxyConfig.ClientProxyMapping;
import org.fengfei.lanproxy.server.config.web.RequestHandler;
import org.fengfei.lanproxy.server.config.web.ResponseInfo;

import com.google.gson.reflect.TypeToken;

import io.netty.handler.codec.http.FullHttpRequest;

final class TunnelCheckRoute implements RequestHandler {

    @Override
    public ResponseInfo request(FullHttpRequest request) {
        Query query = JsonUtil.json2object(request.content().toString(StandardCharsets.UTF_8),
                new TypeToken<Query>() {});
        if (query == null || query.clientKey == null || query.clientKey.trim().isEmpty()
                || query.port < 1 || query.port > 65535 || query.expectedTarget == null) {
            return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "Invalid tunnel check request");
        }

        ProxyConfig config = ProxyConfig.getInstance();
        ClientProxyMapping mapping = findMapping(config, query);
        if (mapping == null || !query.expectedTarget.equals(mapping.getLan())) {
            return ResponseInfo.build(ResponseInfo.CODE_API_NOT_FOUND, "Tunnel configuration has changed");
        }
        if (!"tcp".equalsIgnoreCase(mapping.getProtocol())) {
            return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "Only TCP tunnels can be checked");
        }
        if (!validTarget(mapping.getLan())) {
            return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "Invalid tunnel target");
        }

        Result result = TunnelBackendProbe.check(ProxyChannelManager.getCmdChannel(query.clientKey),
                query.clientKey, mapping.getLan());
        return ResponseInfo.build(new CheckResult(result));
    }

    private static ClientProxyMapping findMapping(ProxyConfig config, Query query) {
        synchronized (config) {
            for (Client client : config.getClients()) {
                if (!query.clientKey.equals(client.getClientKey())) {
                    continue;
                }
                for (ClientProxyMapping mapping : client.getProxyMappings()) {
                    if (Integer.valueOf(query.port).equals(mapping.getInetPort())) {
                        return mapping;
                    }
                }
                break;
            }
        }
        return null;
    }

    private static boolean validTarget(String target) {
        String[] parts = target.split(":", -1);
        if (parts.length != 2 || parts[0].trim().isEmpty() || !parts[1].matches("[0-9]{1,5}")) {
            return false;
        }
        int port = Integer.parseInt(parts[1]);
        return port > 0 && port <= 65535;
    }

    private static final class Query {
        private String clientKey;
        private int port;
        private String expectedTarget;
    }

    private static final class CheckResult {
        private final String status;
        private final long checkedAt = System.currentTimeMillis();

        private CheckResult(Result result) {
            this.status = result.name().toLowerCase(Locale.ROOT);
        }
    }
}
