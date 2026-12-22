package uz.azamatkuanov.httpserver.core;

import java.io.IOException;
import java.nio.channels.SelectionKey;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ConnectionTimeoutManager {

    private final Map<SelectionKey, Long> lastActivityMap = new ConcurrentHashMap<>();
    private final long timeoutMillis;

    public ConnectionTimeoutManager(long timeoutMillis) {
        this.timeoutMillis = timeoutMillis;
    }

    public void touch(SelectionKey key) {
        if (key != null && key.isValid()) {
            lastActivityMap.put(key, System.currentTimeMillis());
        }
    }

    public void remove(SelectionKey key) {
        if (key != null) {
            lastActivityMap.remove(key);
        }
    }

    public int cleanupExpiredConnections() {
        long now = System.currentTimeMillis();
        int closedCount = 0;

        var iterator = lastActivityMap.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<SelectionKey, Long> entry = iterator.next();
            SelectionKey key = entry.getKey();
            long lastActive = entry.getValue();

            if (!key.isValid()) {
                iterator.remove();
                continue;
            }

            if (now - lastActive > timeoutMillis) {
                iterator.remove();
                closeChannelQuietly(key);
                closedCount++;
            }
        }

        if (closedCount > 0) {
            System.out.println("[TimeoutManager] Vaqti o'tgan " + closedCount + " ta ulanish yopildi.");
        }
        return closedCount;
    }

    private void closeChannelQuietly(SelectionKey key) {
        try {
            key.cancel();
            key.channel().close();
        } catch (IOException ignored) {
        }
    }

    public int activeConnectionsCount() {
        return lastActivityMap.size();
    }
}