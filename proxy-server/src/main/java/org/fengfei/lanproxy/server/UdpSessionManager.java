package org.fengfei.lanproxy.server;

import java.net.InetSocketAddress;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server 端 UDP 会话管理器。
 * UDP 无连接，用 NAT 表维护 (inetPort + 用户源地址) → 会话 映射。
 * 60s 无数据的会话自动清理。
 */
public class UdpSessionManager {

    private static Logger logger = LoggerFactory.getLogger(UdpSessionManager.class);

    /** 会话超时时间（毫秒） */
    private static final long SESSION_TIMEOUT_MS = 60L * 1000L;

    /** 最大会话数，超限 LRU 驱逐 */
    private static final int MAX_SESSION = 4096;

    private static final AtomicLong userIdProducer = new AtomicLong(0);

    /**
     * key = inetPort + "|" + userHostAddress + ":" + userPort
     * value = SessionInfo
     */
    private static Map<String, SessionInfo> sessions = new ConcurrentHashMap<String, SessionInfo>();

    /** userId 反向索引 */
    private static Map<String, SessionInfo> userIdIndex = new ConcurrentHashMap<String, SessionInfo>();

    /** 定时清理过期会话 */
    private static ScheduledExecutorService cleaner = Executors.newSingleThreadScheduledExecutor();

    static {
        cleaner.scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                long now = System.currentTimeMillis();
                Iterator<Map.Entry<String, SessionInfo>> it = sessions.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<String, SessionInfo> e = it.next();
                    if (now - e.getValue().lastActiveTime > SESSION_TIMEOUT_MS) {
                        logger.debug("udp session timeout, remove {}", e.getKey());
                        userIdIndex.remove(e.getValue().userId);
                        it.remove();
                    }
                }
            }
        }, SESSION_TIMEOUT_MS, SESSION_TIMEOUT_MS, TimeUnit.MILLISECONDS);
    }

    /** 生成新的 userId */
    public static String newUserId() {
        return String.valueOf(userIdProducer.incrementAndGet());
    }

    /** 构造会话 key */
    public static String sessionKey(int inetPort, InetSocketAddress userAddr) {
        return inetPort + "|" + userAddr.getAddress().getHostAddress() + ":" + userAddr.getPort();
    }

    /**
     * 获取或创建会话。
     * 超过最大会话数时驱逐最旧的。
     */
    public static SessionInfo getOrCreate(String sessionKey, int inetPort, InetSocketAddress userAddr,
                                          String clientKey, String lanInfo) {
        SessionInfo session = sessions.get(sessionKey);
        if (session != null) {
            session.lastActiveTime = System.currentTimeMillis();
            return session;
        }

        // 超限驱逐
        while (sessions.size() >= MAX_SESSION) {
            SessionInfo oldest = null;
            String oldestKey = null;
            for (Map.Entry<String, SessionInfo> e : sessions.entrySet()) {
                if (oldest == null || e.getValue().lastActiveTime < oldest.lastActiveTime) {
                    oldest = e.getValue();
                    oldestKey = e.getKey();
                }
            }
            if (oldestKey != null) {
                sessions.remove(oldestKey);
                logger.debug("udp session LRU evict {}", oldestKey);
            }
        }

        String userId = newUserId();
        session = new SessionInfo(userId, inetPort, userAddr, clientKey, lanInfo);
        sessions.put(sessionKey, session);
        userIdIndex.put(userId, session);
        logger.debug("udp session create {}, userId={}", sessionKey, userId);
        return session;
    }

    /** 获取已有会话（无则返回 null） */
    public static SessionInfo get(String sessionKey) {
        SessionInfo s = sessions.get(sessionKey);
        if (s != null) {
            s.lastActiveTime = System.currentTimeMillis();
        }
        return s;
    }

    /** 通过 userId 反向查 */
    public static SessionInfo getByUserId(String userId) {
        SessionInfo s = userIdIndex.get(userId);
        if (s != null) {
            s.lastActiveTime = System.currentTimeMillis();
        }
        return s;
    }

    /** 移除会话 */
    public static void remove(String sessionKey) {
        SessionInfo s = sessions.remove(sessionKey);
        if (s != null) {
            userIdIndex.remove(s.userId);
        }
    }

    /** 关闭清理线程（Server 停止时调用） */
    public static void shutdown() {
        cleaner.shutdown();
        sessions.clear();
        userIdIndex.clear();
    }

    /** UDP 会话信息 */
    public static class SessionInfo {
        public final String userId;
        public final int inetPort;
        public final InetSocketAddress userAddress;     // 外网用户地址
        public final String clientKey;                     // 对应 Client
        public final String lanInfo;                       // 内网服务地址 "ip:port"
        public volatile long lastActiveTime;

        public SessionInfo(String userId, int inetPort, InetSocketAddress userAddress,
                           String clientKey, String lanInfo) {
            this.userId = userId;
            this.inetPort = inetPort;
            this.userAddress = userAddress;
            this.clientKey = clientKey;
            this.lanInfo = lanInfo;
            this.lastActiveTime = System.currentTimeMillis();
        }
    }
}
