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

    public static void main(String[] args)  {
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

                    if(!key.isValid()) continue;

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
        }catch (IOException e){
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
        ByteBuffer responseBuffer = (ByteBuffer) key.attachment();

        clientChannel.write(responseBuffer);

        if (!responseBuffer.hasRemaining()) {
            closeChannel(key);
        }
    }

    private static void closeChannel(SelectionKey key) {
        try {
            key.cancel();
            key.channel().close();
        } catch (IOException ignored) {
        }
    }
    private static ByteBuffer route(HttpRequest request) {
        String method = request.method();
        String path = request.path();

       if ("/favicon.ico".equals(path)) {
            return buildResponse(204, "No Content", "text/plain", "");
        }

        if ("HEAD".equals(method)) {
            String response = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/plain; charset=UTF-8\r\n" +
                    "Content-Length: 0\r\n" +
                    "Connection: close\r\n" +
                    "\r\n";
            return ByteBuffer.wrap(response.getBytes(StandardCharsets.UTF_8));
        }

        String body = method + " " + path + " ishlayapti!";
        return buildResponse(200, "OK", "text/plain; charset=UTF-8", body);
    }

    private static ByteBuffer buildResponse(int statusCode, String statusText, String contentType, String body) {
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        String response = "HTTP/1.1 " + statusCode + " " + statusText + "\r\n" +
                "Content-Type: " + contentType + "\r\n" +
                "Content-Length: " + bodyBytes.length + "\r\n" +
                "Connection: close\r\n" +
                "\r\n" +
                body;
        return ByteBuffer.wrap(response.getBytes(StandardCharsets.UTF_8));
    }

    private static void processRequestInWorker(SelectionKey key, Selector selector, String rawRequest) {
        try {
            HttpRequest request = HttpRequest.parse(rawRequest);

            if (!"/favicon.ico".equals(request.path())) {
                System.out.println("[" + Thread.currentThread().getName() + "] Request: "
                        + request.method() + " " + request.path());
            }

            ByteBuffer responseBuffer = route(request);

            key.attach(responseBuffer);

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