package uz.azamatkuanov.httpserver.core;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

public class ServerConfig {

    private final int port;
    private final String publicDir;
    private final long idleTimeoutMs;
    private final int bufferPoolSize;
    private final int bufferSizeBytes;
    private final int rateLimitMaxRequests;
    private final long rateLimitWindowMs;

    private ServerConfig(Properties props) {
        this.port = getInt(props, "server.port", 8080);
        this.publicDir = props.getProperty("server.public-dir", "public").trim();
        this.idleTimeoutMs = getLong(props, "connection.idle-timeout-ms", 30_000L);
        this.bufferPoolSize = getInt(props, "buffer.pool-size", 100);
        this.bufferSizeBytes = getInt(props, "buffer.size-bytes", 4096);
        this.rateLimitMaxRequests = getInt(props, "rate-limit.max-requests", 60);
        this.rateLimitWindowMs = getLong(props, "rate-limit.window-ms", 10_000L);
    }

    public static ServerConfig load(String filePath) {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(filePath)) {
            props.load(fis);
            System.out.println("[CONFIG] Sozlamalar yuklandi: " + filePath);
        } catch (IOException e) {
            System.out.println("[CONFIG] " + filePath + " topilmadi, default qiymatlar ishlatiladi.");
        }
        return new ServerConfig(props);
    }

    private static int getInt(Properties props, String key, int defaultValue) {
        String value = props.getProperty(key);
        if (value == null) return defaultValue;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static long getLong(Properties props, String key, long defaultValue) {
        String value = props.getProperty(key);
        if (value == null) return defaultValue;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public int getPort() { return port; }
    public String getPublicDir() { return publicDir; }
    public long getIdleTimeoutMs() { return idleTimeoutMs; }
    public int getBufferPoolSize() { return bufferPoolSize; }
    public int getBufferSizeBytes() { return bufferSizeBytes; }
    public int getRateLimitMaxRequests() { return rateLimitMaxRequests; }
    public long getRateLimitWindowMs() { return rateLimitWindowMs; }
}