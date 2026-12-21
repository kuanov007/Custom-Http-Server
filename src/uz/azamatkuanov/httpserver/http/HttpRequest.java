package uz.azamatkuanov.httpserver.http;

import java.util.HashMap;
import java.util.Map;

public record HttpRequest(
        String method,
        String path,
        String version,
        Map<String, String> headers,
        String body
) {
    public static HttpRequest parse(String rawRequest) {
        String[] parts = rawRequest.split("\r\n\r\n", 2);
        String headerPart = parts[0];
        String body = parts.length > 1 ? parts[1] : "";

        String[] lines = headerPart.split("\r\n");
        if (lines.length == 0 || lines[0].isBlank()) {
            throw new IllegalArgumentException("Blank HTTP request");
        }

        String[] requestLine = lines[0].split(" ");
        String method = requestLine[0].toUpperCase();
        String path = requestLine.length > 1 ? requestLine[1] : "/";
        String version = requestLine.length > 2 ? requestLine[2] : "HTTP/1.1";


        Map<String, String> headers = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            int colonIndex = line.indexOf(':');
            if (colonIndex > 0) {
                String key = line.substring(0, colonIndex).trim().toLowerCase();
                String value = line.substring(colonIndex + 1).trim();
                headers.put(key, value);
            }
        }

        return new HttpRequest(method, path, version, headers, body);
    }
}