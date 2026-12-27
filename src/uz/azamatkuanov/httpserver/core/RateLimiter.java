package uz.azamatkuanov.httpserver.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class RateLimiter {

    private final int maxRequests;
    private final long windowMillis;
    private final Map<String, ClientWindow> clients = new ConcurrentHashMap<>();

    private static class ClientWindow {
        long windowStart;
        final AtomicInteger count = new AtomicInteger(0);

        ClientWindow(long windowStart) {
            this.windowStart = windowStart;
        }
    }

    public RateLimiter(int maxRequests, long windowMillis) {
        this.maxRequests = maxRequests;
        this.windowMillis = windowMillis;
    }

    public boolean isAllowed(String clientIp) {
        long now = System.currentTimeMillis();

        ClientWindow window = clients.computeIfAbsent(clientIp, k -> new ClientWindow(now));

        synchronized (window) {
            if (now - window.windowStart >= windowMillis) {
                window.windowStart = now;
                window.count.set(0);
            }

            if (window.count.get() >= maxRequests) {
                return false;
            }

            window.count.incrementAndGet();
            return true;
        }
    }
}