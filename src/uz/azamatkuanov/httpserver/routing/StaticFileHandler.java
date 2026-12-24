package uz.azamatkuanov.httpserver.routing;

import uz.azamatkuanov.httpserver.http.GzipCompressor;
import uz.azamatkuanov.httpserver.http.HttpRequest;
import uz.azamatkuanov.httpserver.http.HttpResponse;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class StaticFileHandler {

    private final Path publicDir;

    private static final Map<String, String> MIME_TYPES = Map.ofEntries(
            Map.entry("html", "text/html; charset=UTF-8"),
            Map.entry("css", "text/css; charset=UTF-8"),
            Map.entry("js", "application/javascript; charset=UTF-8"),
            Map.entry("json", "application/json; charset=UTF-8"),
            Map.entry("txt", "text/plain; charset=UTF-8"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("ico", "image/x-icon"),
            Map.entry("pdf", "application/pdf")
    );

    public StaticFileHandler(String publicDirPath) {
        this.publicDir = Path.of(publicDirPath).toAbsolutePath().normalize();
    }

    public ByteBuffer serve(HttpRequest request, boolean keepAlive) {
        String requestPath = request.path();
        String targetPath = "/".equals(requestPath) ? "/index.html" : requestPath;

        String relativePath = targetPath.startsWith("/") ? targetPath.substring(1) : targetPath;
        Path resolvedPath = publicDir.resolve(relativePath).normalize();

        if (!resolvedPath.startsWith(publicDir)) {
            byte[] msg = "403 Forbidden".getBytes(StandardCharsets.UTF_8);
            return HttpResponse.buildBytes(403, "Forbidden", "text/plain; charset=UTF-8", msg, keepAlive, false );
        }

        if (!Files.exists(resolvedPath) || Files.isDirectory(resolvedPath)) {
            return null;
        }

        try {
            byte[] fileBytes = Files.readAllBytes(resolvedPath);
            String contentType = getMimeType(resolvedPath.getFileName().toString());
            boolean gzip = false;

            if (GzipCompressor.shouldCompress(request, contentType, fileBytes.length)) {
                int originalSize = fileBytes.length;
                fileBytes = GzipCompressor.compress(fileBytes);
                gzip = true;
                System.out.println("[GZIP] " + targetPath + ": " + originalSize + " -> " + fileBytes.length + " bayt");
            }

            return HttpResponse.buildBytes(200, "OK", contentType, fileBytes, keepAlive, gzip);
        } catch (IOException e) {
            byte[] msg = "500 Internal Server Error".getBytes(StandardCharsets.UTF_8);
            return HttpResponse.buildBytes(500, "Internal Server Error", "text/plain; charset=UTF-8", msg, keepAlive, false);
        }
    }

    private String getMimeType(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex == -1 || dotIndex == fileName.length() - 1) {
            return "application/octet-stream";
        }
        String ext = fileName.substring(dotIndex + 1).toLowerCase();
        return MIME_TYPES.getOrDefault(ext, "application/octet-stream");
    }
}