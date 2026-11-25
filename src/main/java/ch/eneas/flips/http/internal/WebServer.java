package ch.eneas.flips.http.internal;

import ch.eneas.flips.http.HttpRequest;
import ch.eneas.flips.http.HttpResponse;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

final class WebServer implements AutoCloseable {
    private static final int MAX_PATH_LENGTH = 2048;
    private static final Map<String, String> DEFAULT_HEADERS = Map.of(
        "X-Content-Type-Options", "nosniff",
        "X-Frame-Options", "DENY",
        "Referrer-Policy", "no-referrer"
    );

    private final HttpConfig config;
    private final Router router;
    private final Logger logger;
    private final RateLimiter rateLimiter;
    private final Semaphore permits;
    private final HttpServer server;
    private final ExecutorService executor;

    WebServer(HttpConfig config, Router router, Logger logger) throws IOException {
        this.config = config;
        this.router = router;
        this.logger = logger;
        rateLimiter = new RateLimiter(config.rateLimitRequests(), config.rateLimitWindow().toNanos(), System::nanoTime);
        permits = new Semaphore(config.maxConcurrentRequests());

        // read once by the JDK server when it is first used
        System.setProperty("sun.net.httpserver.maxReqTime", String.valueOf(config.requestTimeout().toSeconds()));
        System.setProperty("sun.net.httpserver.maxRspTime", String.valueOf(config.responseTimeout().toSeconds()));
        System.setProperty("sun.net.httpserver.maxConnections", String.valueOf(config.maxConnections()));

        executor = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("flips-http-", 0).factory());
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName(config.bindAddress()), config.port()), 0);
        server.setExecutor(executor);
        server.createContext("/", this::handle);
        server.start();
    }

    int port() {
        return server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(1);
        executor.shutdownNow();
    }

    private void handle(HttpExchange ex) {
        try (ex) {
            send(ex, process(ex));
        } catch (IOException e) {
            logger.debug("Could not send the response", e);
        }
    }

    private HttpResponse process(HttpExchange ex) {
        String method = ex.getRequestMethod();
        String clientIp = ClientIps.resolve(
            ex.getRemoteAddress().getAddress(),
            headerValues(ex.getRequestHeaders(), "X-Forwarded-For"),
            config.trustedProxies()
        );

        RateLimiter.Decision decision = rateLimiter.check(clientIp);
        if (!decision.allowed()) {
            return error(429).header("Retry-After", String.valueOf(decision.retryAfterSeconds()));
        }
        if (!permits.tryAcquire()) {
            return error(503).header("Retry-After", "1");
        }
        try {
            return route(ex, method, clientIp);
        } finally {
            permits.release();
        }
    }

    private HttpResponse route(HttpExchange ex, String method, String clientIp) {
        URI uri = ex.getRequestURI();
        String rawPath = uri.getRawPath();
        if (rawPath == null || !rawPath.startsWith("/")) {
            return error(400);
        }
        if (rawPath.length() > MAX_PATH_LENGTH) {
            return error(414);
        }
        try {
            Router.Result result = router.match(method, rawPath);
            if (result instanceof Router.NotFound) {
                return error(404);
            }
            if (result instanceof Router.MethodNotAllowed(var allowed)) {
                return error(405).header("Allow", String.join(", ", allowed));
            }
            Router.Found found = (Router.Found) result;

            byte[] body = readBody(ex);
            if (body == null) {
                return error(413).header("Connection", "close");
            }
            HttpRequest request = new HttpRequest(
                method, rawPath, found.pathParams(), Paths.parseQuery(uri.getRawQuery()), ex.getRequestHeaders(), body,
                clientIp
            );
            HttpResponse response = found.handler().handle(request);
            if (response == null) {
                throw new IllegalStateException("The handler returned null");
            }
            return response;
        } catch (IllegalArgumentException e) {
            return error(400);
        } catch (Exception e) {
            logger.error("Handler failed for {} {}", method, rawPath, e);
            return error(500);
        }
    }

    private byte[] readBody(HttpExchange ex) throws IOException {
        String contentLength = ex.getRequestHeaders().getFirst("Content-Length");
        if (contentLength != null && Long.parseLong(contentLength) > config.maxBodyBytes()) {
            return null;
        }
        try (InputStream in = ex.getRequestBody()) {
            byte[] body = in.readNBytes(config.maxBodyBytes() + 1);
            return body.length > config.maxBodyBytes() ? null : body;
        }
    }

    private void send(HttpExchange ex, HttpResponse response) throws IOException {
        Headers headers = ex.getResponseHeaders();
        DEFAULT_HEADERS.forEach(headers::set);
        response.headers().forEach(headers::set);

        int status = response.status();
        byte[] body = response.body();
        boolean noBody = body.length == 0 || ex.getRequestMethod().equals("HEAD") || status == 204 || status == 304;
        ex.sendResponseHeaders(status, noBody ? -1 : body.length);
        if (!noBody) {
            ex.getResponseBody().write(body);
        }
    }

    private static HttpResponse error(int status) {
        return HttpResponse.status(status);
    }

    private static List<String> headerValues(Headers headers, String name) {
        List<String> values = headers.get(name);
        return values == null ? List.of() : values;
    }
}
