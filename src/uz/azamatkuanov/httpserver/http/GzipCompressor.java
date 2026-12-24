package uz.azamatkuanov.httpserver.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;

public class GzipCompressor {

    private static final int MIN_COMPRESS_SIZE = 1024;

    public static boolean shouldCompress(HttpRequest request, String contentType, int bodyLength) {
        if (request == null || bodyLength < MIN_COMPRESS_SIZE) {
            return false;
        }

        String acceptEncoding = request.headers().getOrDefault("accept-encoding", "");
        if (!acceptEncoding.toLowerCase().contains("gzip")) {
            return false;
        }

        return isCompressibleType(contentType);
    }

    public static byte[] compress(byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length / 2);
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(data);
        }
        return out.toByteArray();
    }

    private static boolean isCompressibleType(String contentType) {
        if (contentType == null) {
            return false;
        }
        String lower = contentType.toLowerCase();
        return lower.startsWith("text/")
                || lower.contains("application/json")
                || lower.contains("application/javascript")
                || lower.contains("image/svg+xml");
    }
}