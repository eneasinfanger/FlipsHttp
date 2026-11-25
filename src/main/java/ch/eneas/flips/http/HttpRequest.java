package ch.eneas.flips.http;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * A received request.
 *
 * @param method     the upper-case method
 * @param path       the raw (still percent-encoded) path
 * @param pathParams the decoded values of the {@code {name}} segments of the route and the remainder of a trailing
 *                   {@code *} under the key {@code *}
 * @param query      the decoded query parameters
 * @param headers    the headers, looked up case-insensitively
 * @param body       the body, empty if there is none
 * @param clientIp   the IP of the client. It honors {@code X-Forwarded-For} only if the connection comes from a
 *                   trusted proxy.
 */
public record HttpRequest(
    String method,
    String path,
    Map<String, String> pathParams,
    Map<String, List<String>> query,
    Map<String, List<String>> headers,
    byte[] body,
    String clientIp
) {
    public HttpRequest {
        pathParams = Map.copyOf(pathParams);
        query = copyOfLists(query, new LinkedHashMap<>());
        headers = copyOfLists(headers, new TreeMap<>(String.CASE_INSENSITIVE_ORDER));
        body = body.clone();
    }

    private static Map<String, List<String>> copyOfLists(Map<String, List<String>> source,
                                                         Map<String, List<String>> target) {
        source.forEach((k, v) -> target.put(k, List.copyOf(v)));
        return Collections.unmodifiableMap(target);
    }

    public Optional<String> pathParam(String name) {
        return Optional.ofNullable(pathParams.get(name));
    }

    /**
     * @return the first value of the query parameter
     */
    public Optional<String> queryParam(String name) {
        List<String> values = query.get(name);
        return values == null ? Optional.empty() : Optional.of(values.getFirst());
    }

    /**
     * @return the first value of the header
     */
    public Optional<String> header(String name) {
        List<String> values = headers.get(name);
        return values == null ? Optional.empty() : Optional.of(values.getFirst());
    }

    @Override
    public byte[] body() {
        return body.clone();
    }

    public String bodyAsString() {
        return new String(body, StandardCharsets.UTF_8);
    }
}
