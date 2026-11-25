package ch.eneas.flips.http;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An immutable response. Besides the headers set here, the server adds {@code X-Content-Type-Options},
 * {@code X-Frame-Options} and {@code Referrer-Policy}, unless the response sets them itself.
 */
public final class HttpResponse {
    private final int status;
    private final Map<String, String> headers;
    private final byte[] body;

    private HttpResponse(int status, Map<String, String> headers, byte[] body) {
        this.status = status;
        this.headers = headers;
        this.body = body;
    }

    public static HttpResponse status(int status) {
        if (status < 200 || status > 599) {
            throw new IllegalArgumentException("Invalid status " + status);
        }
        return new HttpResponse(status, Map.of(), new byte[0]);
    }

    public static HttpResponse ok() {
        return status(200);
    }

    public static HttpResponse noContent() {
        return status(204);
    }

    public static HttpResponse notFound() {
        return status(404);
    }

    public static HttpResponse text(String text) {
        return status(200).body("text/plain; charset=utf-8", text);
    }

    public static HttpResponse html(String html) {
        return status(200).body("text/html; charset=utf-8", html);
    }

    public static HttpResponse json(String json) {
        return status(200).body("application/json; charset=utf-8", json);
    }

    /**
     * @param location the target, which must not contain line breaks
     */
    public static HttpResponse redirect(String location) {
        return status(303).header("Location", location);
    }

    /**
     * @return a copy with another status
     */
    public HttpResponse withStatus(int newStatus) {
        return status(newStatus).withContent(headers, body);
    }

    /**
     * @return a copy with the header set, which replaces an existing header of the same name
     */
    public HttpResponse header(String name, String value) {
        checkHeader(name, value);
        Map<String, String> copy = new LinkedHashMap<>(headers);
        copy.keySet().removeIf(k -> k.equalsIgnoreCase(name));
        copy.put(name, value);
        return new HttpResponse(status, Map.copyOf(copy), body);
    }

    /**
     * @return a copy with the text as UTF-8 body and the content type
     */
    public HttpResponse body(String contentType, String text) {
        return body(contentType, text.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * @return a copy with the bytes as body and the content type
     */
    public HttpResponse body(String contentType, byte[] bytes) {
        return new HttpResponse(status, header("Content-Type", contentType).headers, bytes.clone());
    }

    public int status() {
        return status;
    }

    public Map<String, String> headers() {
        return headers;
    }

    public byte[] body() {
        return body.clone();
    }

    private HttpResponse withContent(Map<String, String> newHeaders, byte[] newBody) {
        return new HttpResponse(status, newHeaders, newBody);
    }

    private static void checkHeader(String name, String value) {
        if (name.isEmpty() || hasControlChars(name) || hasControlChars(value)) {
            throw new IllegalArgumentException("Invalid header " + name);
        }
    }

    private static boolean hasControlChars(String s) {
        return s.chars().anyMatch(c -> c < 0x20 && c != '\t' || c == 0x7f);
    }
}
