package ch.eneas.flips.http.internal;

import ch.eneas.flips.http.HttpResponse;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;

import static org.assertj.core.api.Assertions.assertThat;

class WebServerTest {
    private final Router router = new Router();
    private final HttpClient client = HttpClient.newHttpClient();
    private WebServer server;

    @BeforeEach
    void startServer() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("port: 0\nmax-body-bytes: 16\nrate-limit: {requests: 8, window-seconds: 60}");
        Object owner = new Object();
        router.register(owner, "GET", "/hello/{name}", r -> HttpResponse.text("hi " + r.pathParam("name").orElseThrow()
            + " " + r.queryParam("q").orElse("-") + " " + r.clientIp()));
        router.register(owner, "POST", "/echo", r -> HttpResponse.text(r.bodyAsString()));
        router.register(owner, "GET", "/boom", r -> {
            throw new IllegalStateException("secret details");
        });
        server = new WebServer(HttpConfig.from(yaml), router, NOPLogger.NOP_LOGGER);
    }

    @AfterEach
    void stopServer() {
        server.close();
    }

    private java.net.http.HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
            .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body))
            .build();
        return client.send(request, BodyHandlers.ofString());
    }

    @Test
    void request_whenRouteMatches_thenAnswersWithParamsAndSafeHeaders() throws Exception {
        // arrange, act
        var response = send("GET", "/hello/bob?q=a%20b", null);
        // assert
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("hi bob a b 127.0.0.1");
        assertThat(response.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
    }

    @Test
    void request_whenUnknownPath_thenNotFound() throws Exception {
        // arrange, act
        var response = send("GET", "/nope", null);
        // assert
        assertThat(response.statusCode()).isEqualTo(404);
    }

    @Test
    void request_whenWrongMethod_thenMethodNotAllowedWithAllow() throws Exception {
        // arrange, act
        var response = send("DELETE", "/echo", null);
        // assert
        assertThat(response.statusCode()).isEqualTo(405);
        assertThat(response.headers().firstValue("Allow")).hasValue("POST");
    }

    @Test
    void request_whenBodyTooLarge_thenPayloadTooLarge() throws Exception {
        // arrange, act
        var response = send("POST", "/echo", "x".repeat(17));
        // assert
        assertThat(response.statusCode()).isEqualTo(413);
    }

    @Test
    void request_whenBodyWithinLimit_thenEchoes() throws Exception {
        // arrange, act
        var response = send("POST", "/echo", "x".repeat(16));
        // assert
        assertThat(response.body()).isEqualTo("x".repeat(16));
    }

    @Test
    void request_whenHandlerThrows_thenGenericServerError() throws Exception {
        // arrange, act
        var response = send("GET", "/boom", null);
        // assert
        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain("secret");
    }

    @Test
    void request_whenControlCharacterInPath_thenBadRequest() throws Exception {
        // arrange, act
        var response = send("GET", "/hello/%00", null);
        // assert
        assertThat(response.statusCode()).isEqualTo(400);
    }

    @Test
    void request_whenRateLimitExceeded_thenTooManyRequests() throws Exception {
        // arrange
        for (int i = 0; i < 8; i++) {
            send("GET", "/nope", null);
        }
        // act
        var response = send("GET", "/nope", null);
        // assert
        assertThat(response.statusCode()).isEqualTo(429);
        assertThat(response.headers().firstValue("Retry-After")).isPresent();
    }
}
