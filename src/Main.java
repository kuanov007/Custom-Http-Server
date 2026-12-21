import dto.HttpRequest;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Main {

    private static final int PORT = 8080;

    private static final ExecutorService workerPool = Executors.newVirtualThreadPerTaskExecutor();

    private record PendingResponse(ByteBuffer buffer, boolean keepAlive) {
    }

    public static void main(String[] args) {
        try {
            Selector selector = Selector.open();

            ServerSocketChannel serverChannel = ServerSocketChannel.open();
            serverChannel.bind(new InetSocketAddress(PORT));

            serverChannel.configureBlocking(false);

            serverChannel.register(selector, SelectionKey.OP_ACCEPT);

            System.out.println("HTTP Server ishga tushdi: http://localhost:" + PORT);

            while (true) {
                selector.select();

                Set<SelectionKey> selectedKeys = selector.selectedKeys();
                Iterator<SelectionKey> iterator = selectedKeys.iterator();

                while (iterator.hasNext()) {
                    SelectionKey key = iterator.next();
                    iterator.remove();

                    if (!key.isValid()) continue;

                    try {
                        if (key.isAcceptable()) {
                            handleAccept(key, selector);
                        } else if (key.isReadable()) {
                            handleRead(key, selector);
                        } else if (key.isWritable()) {
                            handleWrite(key);
                        }
                    } catch (IOException e) {
                        System.err.println("Xatolik: " + e.getMessage());
                        closeChannel(key);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Could not bind to port: " + PORT);
        }
    }

    private static void handleAccept(SelectionKey key, Selector selector) throws IOException {
        ServerSocketChannel serverChannel = (ServerSocketChannel) key.channel();
        SocketChannel clientChannel = serverChannel.accept();
        clientChannel.configureBlocking(false);


        clientChannel.register(selector, SelectionKey.OP_READ);
        System.out.println("Yangi ulanish qabul qilindi: " + clientChannel.getRemoteAddress());
    }

    private static void handleRead(SelectionKey key, Selector selector) throws IOException {
        SocketChannel clientChannel = (SocketChannel) key.channel();
        ByteBuffer buffer = ByteBuffer.allocate(4096);

        int bytesRead = clientChannel.read(buffer);
        if (bytesRead == -1) {
            closeChannel(key);
            return;
        }

        if (bytesRead > 0) {
            buffer.flip();
            String rawRequest = StandardCharsets.UTF_8.decode(buffer).toString();

            key.interestOps(0);

            workerPool.submit(() -> processRequestInWorker(key, selector, rawRequest));
        }
    }

    private static void handleWrite(SelectionKey key) throws IOException {
        SocketChannel clientChannel = (SocketChannel) key.channel();
        PendingResponse pending = (PendingResponse) key.attachment();
        ByteBuffer responseBuffer = pending.buffer();

        clientChannel.write(responseBuffer);

        if (!responseBuffer.hasRemaining()) {
            if (pending.keepAlive()) {
                key.attach(null);
                key.interestOps(SelectionKey.OP_READ);
            } else {
                closeChannel(key);
            }
        }
    }

    private static void closeChannel(SelectionKey key) {
        try {
            key.cancel();
            key.channel().close();
        } catch (IOException ignored) {
        }
    }

    private static ByteBuffer route(HttpRequest request, boolean keepAlive) {
        String method = request.method();
        String path = request.path();

        if ("/favicon.ico".equals(path)) {
            return buildResponse(204, "No Content", "text/plain", "", keepAlive);
        }

        if ("HEAD".equals(method)) {
            String connectionValue = keepAlive ? "keep-alive" : "close";
            String response = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/plain; charset=UTF-8\r\n" +
                    "Content-Length: 0\r\n" +
                    "Connection: close\r\n" +
                    "\r\n";
            return ByteBuffer.wrap(response.getBytes(StandardCharsets.UTF_8));
        }

        String body = method + " " + path + " ishlayapti! (Keep-Alive: " +  keepAlive + ")";
        return buildResponse(200, "OK", "text/plain; charset=UTF-8", body, keepAlive);
    }

    private static ByteBuffer buildResponse(int statusCode, String statusText, String contentType, String body,  boolean keepAlive) {
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        String connectionValue = keepAlive ? "keep-alive" : "close";
        String response = "HTTP/1.1 " + statusCode + " " + statusText + "\r\n" +
                "Content-Type: " + contentType + "\r\n" +
                "Content-Length: " + bodyBytes.length + "\r\n" +
                "Connection: " +  connectionValue + "\r\n" +
                "\r\n" +
                body;
        return ByteBuffer.wrap(response.getBytes(StandardCharsets.UTF_8));
    }

    private static void processRequestInWorker(SelectionKey key, Selector selector, String rawRequest) {
        try {
            HttpRequest request = HttpRequest.parse(rawRequest);

            String connectionHeader = request.headers().getOrDefault("connection", "");
            boolean keepAlive = !"close".equalsIgnoreCase(connectionHeader)
                    && "HTTP/1.1".equalsIgnoreCase(request.version());

            if (!"/favicon.ico".equals(request.path())) {
                System.out.println("[Thread-" + Thread.currentThread().threadId() +
                         " | Keep-Alive: " + keepAlive + "] Request:  " + request.method() + " " + request.path());
            }

            ByteBuffer responseBuffer = route(request, keepAlive);

            key.attach(new PendingResponse(responseBuffer, keepAlive));

            if (key.isValid()) {
                key.interestOps(SelectionKey.OP_WRITE);
                selector.wakeup();
            }
        } catch (Exception e) {
            System.err.println("Worker xatosi: " + e.getMessage());
            closeChannel(key);
        }
    }
}