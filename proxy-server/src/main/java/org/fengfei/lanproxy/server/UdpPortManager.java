package org.fengfei.lanproxy.server;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.netty.channel.Channel;

/**
 * 管理 Server 端按 inetPort 绑定的 UDP 监听 DatagramChannel。
 */
public class UdpPortManager {

    /** inetPort → DatagramChannel */
    private static Map<Integer, Channel> channels = new ConcurrentHashMap<Integer, Channel>();

    public static void put(int inetPort, Channel channel) {
        channels.put(inetPort, channel);
    }

    public static Channel getUserDatagramChannel(int inetPort) {
        return channels.get(inetPort);
    }

    public static void remove(int inetPort) {
        Channel c = channels.remove(inetPort);
        if (c != null && c.isActive()) {
            c.close();
        }
    }
}
