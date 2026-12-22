package uz.azamatkuanov.httpserver.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public class RequestBuffer {

    private static final byte[] HEADER_END = "\r\n\r\n".getBytes(StandardCharsets.US_ASCII);
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private int headerEndIndex = -1;
    private int contentLength = -1;

    public void append(byte[] data, int length) {
        output.write(data, 0, length);
    }

    public boolean isComplete() {
        byte[] bytes = output.toByteArray();


        if (headerEndIndex == -1) {
            headerEndIndex = indexOf(bytes, HEADER_END);
            if (headerEndIndex == -1) {
                return false;
            }
            contentLength = parseContentLength(bytes, headerEndIndex);
        }

        int bodyStart = headerEndIndex + HEADER_END.length;
        int currentBodyLength = bytes.length - bodyStart;

        return currentBodyLength >= contentLength;
    }

    public String consumeRequest() {
        byte[] bytes = output.toByteArray();
        int totalLength = headerEndIndex + HEADER_END.length + contentLength;

        String rawRequest = new String(bytes, 0, Math.min(totalLength, bytes.length), StandardCharsets.UTF_8);

        output.reset();
        if (bytes.length > totalLength) {
            output.write(bytes, totalLength, bytes.length - totalLength);
        }

        headerEndIndex = -1;
        contentLength = -1;
        return rawRequest;
    }

    public void clear() {
        output.reset();
        headerEndIndex = -1;
        contentLength = -1;
    }

    private int parseContentLength(byte[] bytes, int headerEnd) {
        String headers = new String(bytes, 0, headerEnd, StandardCharsets.US_ASCII);
        String[] lines = headers.split("\r\n");

        for (String line : lines) {
            if (line.toLowerCase().startsWith("content-length:")) {
                String value = line.substring("content-length:".length()).trim();
                try {
                    return Integer.parseInt(value);
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
        }
        return 0;
    }

    private int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}