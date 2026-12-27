package uz.azamatkuanov.httpserver.core;

import uz.azamatkuanov.httpserver.http.HttpRequest;
import uz.azamatkuanov.httpserver.http.HttpResponse;
import uz.azamatkuanov.httpserver.routing.Router;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class HttpServer {

    private final int port;
    private final ExecutorService workerPool;
    private final BufferPool bufferPool;
    private final Router router;
    private ConnectionTimeoutManager timeoutManager = new ConnectionTimeoutManager(10_000);
    private final Map<SelectionKey, RequestBuffer> requestBuffers = new ConcurrentHashMap<>();
    private RateLimiter rateLimiter = new RateLimiter(5, 10_000);
    private volatile boolean running = true;
    private Selector selector;
    private ServerSocketChannel serverChannel;

    public HttpServer(ServerConfig config) {
        this.port = config.getPort();
        this.bufferPool = new BufferPool(config.getBufferPoolSize(), config.getBufferSizeBytes());
        this.workerPool = Executors.newVirtualThreadPerTaskExecutor();
        this.timeoutManager = new ConnectionTimeoutManager(config.getIdleTimeoutMs());
        this.rateLimiter = new RateLimiter(config.getRateLimitMaxRequests(), config.getRateLimitWindowMs());
        this.router = new Router(config.getPublicDir());
    }

    public void start() {
        try {
            selector = Selector.open();
            serverChannel = ServerSocketChannel.open();
            serverChannel.bind(new InetSocketAddress(port));
            serverChannel.configureBlocking(false);
            serverChannel.register(selector, SelectionKey.OP_ACCEPT);

            Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown, "shutdown-hook"));

            System.out.println("HTTP Server ishga tushdi: http://localhost:" + port);


            while (running && selector.isOpen()) {
                selector.select(1000);

                if(!running) {
                    break;
                }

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
                timeoutManager.cleanupExpiredConnections();
            }
        } catch (IOException e) {
            System.err.println("Could not bind to port: " + port);
        }
    }

    private void handleAccept(SelectionKey key, Selector selector) throws IOException {
        ServerSocketChannel serverChannel = (ServerSocketChannel) key.channel();
        SocketChannel clientChannel = serverChannel.accept();
        clientChannel.configureBlocking(false);

        SelectionKey clientKey = clientChannel.register(selector, SelectionKey.OP_READ);
        timeoutManager.touch(clientKey);

        System.out.println("Yangi ulanish qabul qilindi: " + clientChannel.getRemoteAddress());
    }

    private void handleRead(SelectionKey key, Selector selector) throws IOException {
        SocketChannel clientChannel = (SocketChannel) key.channel();
        ByteBuffer buffer = bufferPool.acquire();

        try {
            int bytesRead = clientChannel.read(buffer);
            if (bytesRead == -1) {
                closeChannel(key);
                return;
            }

            if (bytesRead > 0) {
                timeoutManager.touch(key);
                buffer.flip();

                byte[] chunk = new byte[buffer.remaining()];
                buffer.get(chunk);

                RequestBuffer reqBuffer = requestBuffers.computeIfAbsent(key, k -> new RequestBuffer());
                reqBuffer.append(chunk, chunk.length);

                if (reqBuffer.isComplete()) {
                    String rawRequest = reqBuffer.consumeRequest();
                    key.interestOps(0);
                    workerPool.submit(() -> processRequestInWorker(key, selector, rawRequest));
                }
            }
        } finally {
            bufferPool.release(buffer);
        }
    }

    private void handleWrite(SelectionKey key) throws IOException {
        SocketChannel clientChannel = (SocketChannel) key.channel();
        PendingResponse pending = (PendingResponse) key.attachment();
        ByteBuffer responseBuffer = pending.buffer();
        timeoutManager.touch(key);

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

    private void processRequestInWorker(SelectionKey key, Selector selector, String rawRequest) {
        try {
            HttpRequest request = HttpRequest.parse(rawRequest);

            String connectionHeader = request.headers().getOrDefault("connection", "");
            boolean keepAlive = !"close".equalsIgnoreCase(connectionHeader)
                    && "HTTP/1.1".equalsIgnoreCase(request.version());

            if (!"/favicon.ico".equals(request.path())) {
                System.out.println("[Thread-" + Thread.currentThread().threadId() +
                        " | Keep-Alive: " + keepAlive + " | Pool bo'sh buferlar: " + bufferPool.availableCount() +
                        "] Request: " + request.method() + " " + request.path());
            }

            SocketChannel clientChannel = (SocketChannel) key.channel();
            String clientIp = "unknown";
            try {
                InetSocketAddress remoteAddress = (InetSocketAddress) clientChannel.getRemoteAddress();
                if (remoteAddress != null) {
                    clientIp = remoteAddress.getAddress().getHostAddress();
                }
            } catch (IOException ignored) {
            }

            if (!rateLimiter.isAllowed(clientIp)) {
                byte[] body = "429 Too Many Requests. Iltimos, biroz kuting.\n".getBytes(StandardCharsets.UTF_8);
                ByteBuffer responseBuffer = HttpResponse.buildBytes(
                        429, "Too Many Requests", "text/plain; charset=UTF-8", body, keepAlive, false
                );
                key.attach(new PendingResponse(responseBuffer, keepAlive));
                if (key.isValid()) {
                    key.interestOps(SelectionKey.OP_WRITE);
                    selector.wakeup();
                }
                return;
            }

            ByteBuffer responseBuffer = router.route(request, keepAlive);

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

    private void closeChannel(SelectionKey key) {
        timeoutManager.remove(key);
        requestBuffers.remove(key);
        try {
            key.cancel();
            key.channel().close();
        } catch (IOException ignored) {
        }
    }

    public void shutdown() {
        if (!running) {
            return;
        }
        System.out.println("\n[SHUTDOWN] Server to'xtatilmoqda, faol so'rovlar yakunlanishi kutilmoqda...");
        running = false;

        try {
            if (selector != null && selector.isOpen()) {
                selector.wakeup();
            }
            if (serverChannel != null && serverChannel.isOpen()) {
                serverChannel.close();
            }
        } catch (IOException e) {
            System.err.println("[SHUTDOWN] ServerSocketChannel yopishda xato: " + e.getMessage());
        }

        workerPool.shutdown();
        try {
            if (!workerPool.awaitTermination(5, TimeUnit.SECONDS)) {
                System.out.println("[SHUTDOWN] Vaqt tugadi, qolgan tasklar majburiy to'xtatilmoqda...");
                workerPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            workerPool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        try {
            if (selector != null && selector.isOpen()) {
                for (SelectionKey key : selector.keys()) {
                    key.channel().close();
                }
                selector.close();
            }
        } catch (IOException e) {
            System.err.println("[SHUTDOWN] Selector yopishda xato: " + e.getMessage());
        }

        System.out.println("[SHUTDOWN] Server to'liq va xavfsiz to'xtatildi.");
    }
}