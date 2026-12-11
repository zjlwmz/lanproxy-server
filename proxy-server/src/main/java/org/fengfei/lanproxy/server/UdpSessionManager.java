package org.fengfei.lanproxy.server;

import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Routes UDP replies to the public sender that opened the session. */
public final class UdpSessionManager {
    private static final long TIMEOUT = TimeUnit.SECONDS.toNanos(60);
    private static final int MAX_SESSIONS = 4096;
    private static final Map<String, SessionInfo> sessions =
            new LinkedHashMap<String, SessionInfo>(16, 0.75f, true);
    private static final Map<String, SessionInfo> sessionsById = new HashMap<String, SessionInfo>();

    private UdpSessionManager() {
    }

    public static synchronized SessionInfo getOrCreate(int inetPort, InetSocketAddress sender,
            UdpClientRegistration registration, String lanInfo) {
        String key = inetPort + "|" + sender;
        long now = System.nanoTime();
        SessionInfo existing = sessions.get(key);
        if (existing != null) {
            if (existing.registration == registration && existing.lanInfo.equals(lanInfo)
                    && now - existing.lastActiveTime < TIMEOUT) {
                existing.lastActiveTime = now;
                return existing;
            }
            sessions.remove(key);
            sessionsById.remove(existing.userId);
        }
        if (sessions.size() >= MAX_SESSIONS) {
            Iterator<SessionInfo> oldest = sessions.values().iterator();
            sessionsById.remove(oldest.next().userId);
            oldest.remove();
        }
        SessionInfo session = new SessionInfo(key, inetPort, sender, registration, lanInfo, now);
        sessions.put(key, session);
        sessionsById.put(session.userId, session);
        return session;
    }

    public static synchronized SessionInfo getByUserId(String userId, UdpClientRegistration registration) {
        SessionInfo session = sessionsById.get(userId);
        long now = System.nanoTime();
        if (session == null || session.registration != registration || now - session.lastActiveTime >= TIMEOUT) {
            return null;
        }
        session.lastActiveTime = now;
        sessions.get(session.key); // Move the session to the end of the access-ordered map.
        return session;
    }

    public static synchronized void expireIdleSessions() {
        long now = System.nanoTime();
        Iterator<SessionInfo> iterator = sessions.values().iterator();
        while (iterator.hasNext()) {
            SessionInfo session = iterator.next();
            if (now - session.lastActiveTime >= TIMEOUT) {
                sessionsById.remove(session.userId);
                iterator.remove();
            }
        }
    }

    public static synchronized void removePort(int inetPort) {
        Iterator<SessionInfo> iterator = sessions.values().iterator();
        while (iterator.hasNext()) {
            SessionInfo session = iterator.next();
            if (session.inetPort == inetPort) {
                sessionsById.remove(session.userId);
                iterator.remove();
            }
        }
    }

    public static synchronized void clear() {
        sessions.clear();
        sessionsById.clear();
    }

    public static final class SessionInfo {
        public final String userId = UUID.randomUUID().toString();
        public final int inetPort;
        public final InetSocketAddress userAddress;
        public final UdpClientRegistration registration;
        public final String lanInfo;
        private final String key;
        private long lastActiveTime;

        private SessionInfo(String key, int inetPort, InetSocketAddress userAddress,
                UdpClientRegistration registration, String lanInfo, long now) {
            this.key = key;
            this.inetPort = inetPort;
            this.userAddress = userAddress;
            this.registration = registration;
            this.lanInfo = lanInfo;
            this.lastActiveTime = now;
        }
    }
}
