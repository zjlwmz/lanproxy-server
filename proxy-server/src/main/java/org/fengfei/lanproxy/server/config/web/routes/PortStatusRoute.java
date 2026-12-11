package org.fengfei.lanproxy.server.config.web.routes;

import java.io.IOException;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.nio.channels.DatagramChannel;
import java.nio.channels.ServerSocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.fengfei.lanproxy.common.JsonUtil;
import org.fengfei.lanproxy.server.config.ProxyConfig;
import org.fengfei.lanproxy.server.config.ProxyConfig.Client;
import org.fengfei.lanproxy.server.config.ProxyConfig.ClientProxyMapping;
import org.fengfei.lanproxy.server.config.web.RequestHandler;
import org.fengfei.lanproxy.server.config.web.ResponseInfo;

import com.google.gson.reflect.TypeToken;

import io.netty.handler.codec.http.FullHttpRequest;

final class PortStatusRoute implements RequestHandler {

    private static final int PAGE_SIZE = 128;

    @Override
    public ResponseInfo request(FullHttpRequest request) {
        Query query = JsonUtil.json2object(request.content().toString(StandardCharsets.UTF_8),
                new TypeToken<Query>() {});
        if (query == null || (!"tcp".equals(query.protocol) && !"udp".equals(query.protocol))) {
            return ResponseInfo.build(ResponseInfo.CODE_INVILID_PARAMS, "Invalid port status query");
        }

        ProxyConfig config = ProxyConfig.getInstance();
        boolean tcp = "tcp".equals(query.protocol);
        if (query.random) {
            return ResponseInfo.build(Collections.singletonMap("port", findFreePort(config, tcp)));
        }

        int rangeStart = config.getTunnelPortStart();
        int rangeEnd = config.getTunnelPortEnd();
        int anchor = query.port >= rangeStart && query.port <= rangeEnd ? query.port : rangeStart;
        int start = rangeStart + (anchor - rangeStart) / PAGE_SIZE * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE - 1, rangeEnd);
        List<PortStatus> ports = new ArrayList<>(end - start + 1);
        // A temporary bind must not overlap a config update that starts tunnel listeners.
        synchronized (config) {
            Map<Integer, String> proxyNames = new HashMap<>();
            for (Client client : config.getClients()) {
                for (ClientProxyMapping mapping : client.getProxyMappings()) {
                    proxyNames.put(mapping.getInetPort(), mapping.getName());
                }
            }
            for (int port = start; port <= end; port++) {
                ports.add(proxyNames.containsKey(port)
                        ? new PortStatus(port, "occupied", "configured", proxyNames.get(port))
                        : checkPort(port, tcp));
            }
        }
        return ResponseInfo.build(new PortPage(rangeStart, rangeEnd, start, end, ports));
    }

    private static Integer findFreePort(ProxyConfig config, boolean tcp) {
        int start = config.getTunnelPortStart();
        int end = config.getTunnelPortEnd();
        List<Integer> candidates = new ArrayList<>(end - start + 1);
        for (int port = start; port <= end; port++) {
            candidates.add(port);
        }
        Collections.shuffle(candidates, ThreadLocalRandom.current());

        for (int port : candidates) {
            // Release the config lock between checks so a large range cannot hold up config updates.
            synchronized (config) {
                if (!config.isUserPortConfigured(port) && "free".equals(checkPort(port, tcp).status)) {
                    return port;
                }
            }
        }
        return null;
    }

    private static PortStatus checkPort(int port, boolean tcp) {
        InetSocketAddress address = new InetSocketAddress(port);
        try {
            if (tcp) {
                try (ServerSocketChannel channel = ServerSocketChannel.open()) {
                    channel.bind(address);
                }
            } else {
                try (DatagramChannel channel = DatagramChannel.open()) {
                    channel.bind(address);
                }
            }
            return new PortStatus(port, "free", "free");
        } catch (BindException e) {
            return new PortStatus(port, "occupied", "bind_failed");
        } catch (IOException | SecurityException e) {
            return new PortStatus(port, "unknown", "unknown");
        }
    }

    private static final class Query {
        private String protocol;
        private int port;
        private boolean random;
    }

    private static final class PortPage {
        private final int rangeStart;
        private final int rangeEnd;
        private final int start;
        private final int end;
        private final List<PortStatus> ports;

        private PortPage(int rangeStart, int rangeEnd, int start, int end, List<PortStatus> ports) {
            this.rangeStart = rangeStart;
            this.rangeEnd = rangeEnd;
            this.start = start;
            this.end = end;
            this.ports = ports;
        }
    }

    private static final class PortStatus {
        private final int port;
        private final String status;
        private final String reason;
        private final String proxyName;

        private PortStatus(int port, String status, String reason) {
            this(port, status, reason, null);
        }

        private PortStatus(int port, String status, String reason, String proxyName) {
            this.port = port;
            this.status = status;
            this.reason = reason;
            this.proxyName = proxyName;
        }
    }
}
