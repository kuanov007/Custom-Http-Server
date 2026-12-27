# Custom Java NIO HTTP/1.1 Server

A non-blocking HTTP/1.1 server built from scratch in pure **Java 21** using `java.nio` — zero external frameworks (no Spring, Netty, or Tomcat).

## Features

- **Reactor Event Loop (`Selector`)** — Handles concurrent connections on a single non-blocking I/O loop.
- **Java 21 Virtual Threads** — Offloads request parsing, routing, and file I/O using `Executors.newVirtualThreadPerTaskExecutor()`.
- **HTTP Keep-Alive** — Supports persistent TCP connections to reduce handshake overhead.
- **Direct `BufferPool`** — Thread-safe pooling of off-heap Direct `ByteBuffer` instances to minimize GC pressure.
- **Idle Connection Timeout** — `ConnectionTimeoutManager` tracks per-connection activity and closes inactive sockets.
- **TCP Fragmentation Handling** — `RequestBuffer` assembles chunked TCP streams and full `Content-Length` bodies (e.g., large `POST` requests).
- **Static File Serving & Security** — MIME-type mapping with strict Path Traversal protection (`normalize()` + `startsWith()`).
- **GZIP Compression** — Compresses text-based responses (`HTML`, `CSS`, `JS`, `JSON`) over 1 KB when the client sends `Accept-Encoding: gzip`.
- **Rate Limiting** — IP-based fixed-window `RateLimiter` returning `429 Too Many Requests`.
- **Graceful Shutdown** — JVM shutdown hook stops accepting new connections, drains active virtual threads, and closes open channels cleanly.
- **External Configuration** — Tunable via `server.properties` without recompiling.

## Benchmark

Tested locally using [`wrk`](https://github.com/wg/wrk) with **4 threads** and **100 concurrent connections** for **10 seconds**:

| Endpoint | Requests/sec | Total Requests (10s) | Avg Latency | Max Latency | Transfer/sec |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `GET /bir` (Plain text) | **77,001.74** | 771,055 | 2.05 ms | 211.52 ms | 10.50 MB |
| `GET /` (Static `index.html`) | **66,491.47** | 665,867 | 2.25 ms | 84.57 ms | 223.52 MB |
| `GET /` (Static + `GZIP`) | **30,622.75** | 307,724 | 5.39 ms | 215.92 ms | 37.76 MB |

### Key Observation (CPU vs. Bandwidth Trade-off)
- Enabling **GZIP** reduced network bandwidth by nearly **6x** (`223.52 MB/s` → `37.76 MB/s`).
- Because responses were compressed on the fly per request, CPU overhead lowered raw throughput on `localhost` (`66,491` → `30,622` req/s). On real-world networks, smaller payloads significantly improve page load times.

## Project Structure

```text
src/uz/azamatkuanov/httpserver/
├── Main.java
├── core/
│   ├── BufferPool.java
│   ├── ConnectionTimeoutManager.java
│   ├── HttpServer.java
│   ├── PendingResponse.java
│   ├── RateLimiter.java
│   ├── RequestBuffer.java
│   └── ServerConfig.java
├── http/
│   ├── GzipCompressor.java
│   ├── HttpRequest.java
│   └── HttpResponse.java
└── routing/
    ├── Router.java
    └── StaticFileHandler.java
public/
└── index.html
server.properties
