package org.fengfei.lanproxy.server.config;

import java.io.File;
import java.io.IOException;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.fengfei.lanproxy.common.Config;
import org.fengfei.lanproxy.common.JsonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.reflect.TypeToken;

/**
 * server config
 *
 * @author fengfei
 *
 */
public class ProxyConfig implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 配置文件为config.json */
    public static final String CONFIG_FILE;

    private static Logger logger = LoggerFactory.getLogger(ProxyConfig.class);

    static {

        // 代理配置信息存放在用户根目录下
        String dataPath = System.getProperty("user.home") + "/" + ".lanproxy/";
        File file = new File(dataPath);
        if (!file.isDirectory()) {
            file.mkdir();
        }

        CONFIG_FILE = dataPath + "/config.json";
    }

    /** 代理服务器绑定主机host */
    private String serverBind;

    /** 代理服务器与代理客户端通信端口 */
    private Integer serverPort;

    private final int tunnelPortStart;

    private final int tunnelPortEnd;

    /** 配置服务绑定主机host */
    private String configServerBind;

    /** 配置服务端口 */
    private Integer configServerPort;

    /** 配置服务管理员用户名 */
    private String configAdminUsername;

    /** 配置服务管理员密码 */
    private String configAdminPassword;

    /** 代理客户端，支持多个客户端 */
    private List<Client> clients;
    private String revision = UUID.randomUUID().toString();

    /** 更新配置后保证在其他线程即时生效 */
    private static ProxyConfig instance = new ProxyConfig();;

    /** 代理服务器为各个代理客户端（key）开启对应的端口列表（value） */
    private volatile Map<String, List<Integer>> clientInetPortMapping = new HashMap<String, List<Integer>>();

    /** 代理服务器上的每个对外端口（key）对应的代理客户端背后的真实服务器信息（value） */
    private volatile Map<Integer, String> inetPortLanInfoMapping = new HashMap<Integer, String>();

    private volatile Map<Integer, UdpMapping> udpMappings = new HashMap<Integer, UdpMapping>();

    /** 配置变化监听器 */
    private List<ConfigChangedListener> configChangedListeners = new ArrayList<ConfigChangedListener>();

    private ProxyConfig() {

        // 代理服务器主机和端口配置初始化
        this.serverPort = Config.getInstance().getIntValue("server.port");
        this.serverBind = Config.getInstance().getStringValue("server.bind", "0.0.0.0");

        String tunnelPortRange = Config.getInstance()
                .getStringValue("server.tunnel.port-range", "9000-9100").trim();
        if (!tunnelPortRange.matches("[0-9]{1,5}\\s*-\\s*[0-9]{1,5}")) {
            throw new IllegalArgumentException("server.tunnel.port-range must use start-end format");
        }
        String[] tunnelPorts = tunnelPortRange.split("\\s*-\\s*");
        this.tunnelPortStart = Integer.parseInt(tunnelPorts[0]);
        this.tunnelPortEnd = Integer.parseInt(tunnelPorts[1]);
        if (tunnelPortStart < 1 || tunnelPortEnd > 65535 || tunnelPortStart > tunnelPortEnd) {
            throw new IllegalArgumentException("server.tunnel.port-range must be within 1-65535, in ascending order");
        }

        // 配置服务器主机和端口配置初始化
        this.configServerPort = Config.getInstance().getIntValue("config.server.port");
        this.configServerBind = Config.getInstance().getStringValue("config.server.bind", "0.0.0.0");

        // 配置服务器管理员登录认证信息
        this.configAdminUsername = Config.getInstance().getStringValue("config.admin.username");
        this.configAdminPassword = Config.getInstance().getStringValue("config.admin.password");

        logger.info(
                "config init serverBind {}, serverPort {}, configServerBind {}, configServerPort {}, configAdminUsername {}, configAdminPassword {}",
                serverBind, serverPort, configServerBind, configServerPort, configAdminUsername, configAdminPassword);

        loadConfig();
    }

    public Integer getServerPort() {
        return this.serverPort;
    }

    public int getTunnelPortStart() {
        return tunnelPortStart;
    }

    public int getTunnelPortEnd() {
        return tunnelPortEnd;
    }

    public String getServerBind() {
        return serverBind;
    }

    public void setServerBind(String serverBind) {
        this.serverBind = serverBind;
    }

    public String getConfigServerBind() {
        return configServerBind;
    }

    public void setConfigServerBind(String configServerBind) {
        this.configServerBind = configServerBind;
    }

    public Integer getConfigServerPort() {
        return configServerPort;
    }

    public void setConfigServerPort(Integer configServerPort) {
        this.configServerPort = configServerPort;
    }

    public String getConfigAdminUsername() {
        return configAdminUsername;
    }

    public void setConfigAdminUsername(String configAdminUsername) {
        this.configAdminUsername = configAdminUsername;
    }

    public String getConfigAdminPassword() {
        return configAdminPassword;
    }

    public void setConfigAdminPassword(String configAdminPassword) {
        this.configAdminPassword = configAdminPassword;
    }

    public void setServerPort(Integer serverPort) {
        this.serverPort = serverPort;
    }

    public List<Client> getClients() {
        return clients;
    }

    public synchronized String getRevision() {
        return revision;
    }

    public synchronized String updateIfCurrent(String expectedRevision, List<Client> clients) throws IOException {
        if (!revision.equals(expectedRevision)) {
            return null;
        }
        applyConfig(clients, true);
        return revision;
    }

    private void loadConfig() {
        Path file = Paths.get(CONFIG_FILE);
        try {
            List<Client> loaded = Files.exists(file)
                    ? JsonUtil.json2object(new String(Files.readAllBytes(file), StandardCharsets.UTF_8),
                            new TypeToken<List<Client>>() {})
                    : null;
            applyConfig(loaded == null ? Collections.<Client>emptyList() : loaded, false);
        } catch (IOException e) {
            throw new IllegalStateException("Could not load proxy configuration", e);
        }
    }

    private void applyConfig(List<Client> clients, boolean persist) throws IOException {
        Map<String, List<Integer>> clientInetPortMapping = new HashMap<String, List<Integer>>();
        Map<Integer, String> inetPortLanInfoMapping = new HashMap<Integer, String>();
        Map<Integer, UdpMapping> udpMappings = new HashMap<Integer, UdpMapping>();

        for (Client client : clients) {
            if (client == null || client.getClientKey() == null || client.getClientKey().trim().isEmpty()) {
                throw new IllegalArgumentException("客户端密钥不能为空");
            }
            String clientKey = client.getClientKey();
            if (clientInetPortMapping.containsKey(clientKey)) {
                throw new IllegalArgumentException("客户端密钥不能重复");
            }
            client.setStatus(0);
            client.setHostIp(null);
            if (client.getProxyMappings() == null) {
                client.setProxyMappings(new ArrayList<ClientProxyMapping>());
            }
            List<Integer> ports = new ArrayList<Integer>();
            clientInetPortMapping.put(clientKey, ports);
            for (ClientProxyMapping mapping : client.getProxyMappings()) {
                if (mapping == null || mapping.getInetPort() == null) {
                    throw new IllegalArgumentException("公网端口不能为空");
                }
                Integer port = mapping.getInetPort();
                if (inetPortLanInfoMapping.containsKey(port)) {
                    throw new IllegalArgumentException("一个公网端口只能映射一个后端信息，不能重复: " + port);
                }
                String protocol = mapping.getProtocol();
                if (persist) {
                    if (port < 1 || port > 65535 || ((port < tunnelPortStart || port > tunnelPortEnd)
                            && !this.inetPortLanInfoMapping.containsKey(port))) {
                        throw new IllegalArgumentException("公网端口须在 " + tunnelPortStart + "–" + tunnelPortEnd + " 范围内");
                    }
                    if (!"tcp".equalsIgnoreCase(protocol) && !"udp".equalsIgnoreCase(protocol)) {
                        throw new IllegalArgumentException("隧道协议必须为 TCP 或 UDP");
                    }
                    if (mapping.getLan() == null || mapping.getLan().trim().isEmpty()) {
                        throw new IllegalArgumentException("内网地址不能为空");
                    }
                }
                ports.add(port);
                inetPortLanInfoMapping.put(port, mapping.getLan());
                if ("udp".equalsIgnoreCase(protocol)) {
                    udpMappings.put(port, new UdpMapping(clientKey, mapping.getLan()));
                }
            }
        }

        if (persist) {
            persistConfig(clients);
            revision = UUID.randomUUID().toString();
        }
        this.clientInetPortMapping = clientInetPortMapping;
        this.inetPortLanInfoMapping = inetPortLanInfoMapping;
        this.clients = clients;
        this.udpMappings = udpMappings;
        notifyconfigChangedListeners();
    }

    private void persistConfig(List<Client> clients) throws IOException {
        Path file = Paths.get(CONFIG_FILE);
        Path staged = Files.createTempFile(file.getParent(), "config-", ".tmp");
        try {
            Files.write(staged, JsonUtil.object2json(clients).getBytes(StandardCharsets.UTF_8));
            Files.move(staged, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(staged);
            } catch (IOException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw e;
        }
    }

    /**
     * 配置更新通知
     */
    private void notifyconfigChangedListeners() {
        List<ConfigChangedListener> changedListeners = new ArrayList<ConfigChangedListener>(configChangedListeners);
        for (ConfigChangedListener changedListener : changedListeners) {
            try {
                changedListener.onChanged();
            } catch (RuntimeException e) {
                logger.error("Could not notify a proxy configuration listener", e);
            }
        }
    }

    /**
     * 添加配置变化监听器
     *
     * @param configChangedListener
     */
    public void addConfigChangedListener(ConfigChangedListener configChangedListener) {
        configChangedListeners.add(configChangedListener);
    }

    /**
     * 移除配置变化监听器
     *
     * @param configChangedListener
     */
    public void removeConfigChangedListener(ConfigChangedListener configChangedListener) {
        configChangedListeners.remove(configChangedListener);
    }

    /**
     * 获取代理客户端对应的代理服务器端口
     *
     * @param clientKey
     * @return
     */
    public List<Integer> getClientInetPorts(String clientKey) {
        return clientInetPortMapping.get(clientKey);
    }

    /**
     * 获取所有的clientKey
     *
     * @return
     */
    public Set<String> getClientKeySet() {
        return clientInetPortMapping.keySet();
    }

    /**
     * 根据代理服务器端口获取后端服务器代理信息
     *
     * @param port
     * @return
     */
    public String getLanInfo(Integer port) {
        return inetPortLanInfoMapping.get(port);
    }

    /**
     * 返回需要绑定在代理服务器的端口（用于用户请求）
     *
     * @return
     */
    public List<Integer> getUserPorts() {
        List<Integer> ports = new ArrayList<Integer>();
        Iterator<Integer> ite = inetPortLanInfoMapping.keySet().iterator();
        while (ite.hasNext()) {
            ports.add(ite.next());
        }

        return ports;
    }

    public boolean isUserPortConfigured(int port) {
        return inetPortLanInfoMapping.containsKey(port);
    }

    /** 返回指定协议（"tcp"/"udp"）的 inetPort 列表 */
    public List<Integer> getUserPortsByProtocol(final String protocol) {
        List<Integer> ports = new ArrayList<Integer>();
        for (Client client : clients) {
            for (ClientProxyMapping m : client.getProxyMappings()) {
                if (protocol.equalsIgnoreCase(m.getProtocol())) {
                    ports.add(m.getInetPort());
                }
            }
        }
        return ports;
    }

    public UdpMapping getUdpMapping(int port) {
        return udpMappings.get(port);
    }

    public static final class UdpMapping {
        public final String clientKey;
        public final String lanInfo;

        private UdpMapping(String clientKey, String lanInfo) {
            this.clientKey = clientKey;
            this.lanInfo = lanInfo;
        }
    }

    public static ProxyConfig getInstance() {
        return instance;
    }

    /**
     * 代理客户端
     *
     * @author fengfei
     *
     */
    public static class Client implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 客户端备注名称 */
        private String name;

        /** 代理客户端唯一标识key */
        private String clientKey;

        /** 代理客户端与其后面的真实服务器映射关系 */
        private List<ClientProxyMapping> proxyMappings;

        private int status;

        /** 客户端主机IP地址（运行时填充） */
        private String hostIp;

        public String getClientKey() {
            return clientKey;
        }

        public void setClientKey(String clientKey) {
            this.clientKey = clientKey;
        }

        public List<ClientProxyMapping> getProxyMappings() {
            return proxyMappings;
        }

        public void setProxyMappings(List<ClientProxyMapping> proxyMappings) {
            this.proxyMappings = proxyMappings;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public int getStatus() {
            return status;
        }

        public void setStatus(int status) {
            this.status = status;
        }

        public String getHostIp() {
            return hostIp;
        }

        public void setHostIp(String hostIp) {
            this.hostIp = hostIp;
        }

    }

    /**
     * 代理客户端与其后面真实服务器映射关系
     *
     * @author fengfei
     *
     */
    public static class ClientProxyMapping {

        /** 代理服务器端口 */
        private Integer inetPort;

        /** 需要代理的网络信息（代理客户端能够访问），格式 192.168.1.99:80 (必须带端口) */
        private String lan;

        /** 备注名称 */
        private String name;

        /**
         * 协议类型：tcp 或 udp，默认 tcp。
         * 注意：同一个 inetPort 不能同时配置 TCP 和 UDP。
         */
        private String protocol = "tcp";

        public Integer getInetPort() {
            return inetPort;
        }

        public void setInetPort(Integer inetPort) {
            this.inetPort = inetPort;
        }

        public String getLan() {
            return lan;
        }

        public void setLan(String lan) {
            this.lan = lan;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getProtocol() {
            return protocol == null ? "tcp" : protocol;
        }

        public void setProtocol(String protocol) {
            this.protocol = protocol;
        }

    }

    /**
     * 配置更新回调
     *
     * @author fengfei
     *
     */
    public static interface ConfigChangedListener {

        void onChanged();
    }
}
