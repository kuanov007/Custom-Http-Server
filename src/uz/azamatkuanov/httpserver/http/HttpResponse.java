package uz.azamatkuanov.httpserver.http;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class HttpResponse {

    public static ByteBuffer build(int statusCode, String statusText, String contentType, String body, boolean keepAlive) {
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        String connectionValue = keepAlive ? "keep-alive" : "close";
        String response = "HTTP/1.1 " + statusCode + " " + statusText + "\r\n" +
                "Content-Type: " + contentType + "\r\n" +
                "Content-Length: " + bodyBytes.length + "\r\n" +
                "Connection: " + connectionValue + "\r\n" +
                "\r\n" +
                body;
        return ByteBuffer.wrap(response.getBytes(StandardCharsets.UTF_8));
    }

    public static ByteBuffer buildHeadOk(boolean keepAlive) {
        String connectionValue = keepAlive ? "keep-alive" : "close";
        String response = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/plain; charset=UTF-8\r\n" +
                "Content-Length: 0\r\n" +
                "Connection: " + connectionValue + "\r\n" +
                "\r\n";
        return ByteBuffer.wrap(response.getBytes(StandardCharsets.UTF_8));
    }
    public static ByteBuffer buildBytes(int statusCode, String statusText, String contentType,
                                        byte[] bodyBytes, boolean keepAlive) {
        String connectionValue = keepAlive ? "keep-alive" : "close";
        String headers = "HTTP/1.1 " + statusCode + " " + statusText + "\r\n" +
                "Content-Type: " + contentType + "\r\n" +
                "Content-Length: " + bodyBytes.length + "\r\n" +
                "Connection: " + connectionValue + "\r\n" +
                "\r\n";

        byte[] headerBytes = headers.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(headerBytes.length + bodyBytes.length);
        buffer.put(headerBytes);
        buffer.put(bodyBytes);
        buffer.flip();
        return buffer;
    }
}