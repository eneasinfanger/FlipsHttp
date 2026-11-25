package ch.eneas.flips.http.internal;

import lombok.experimental.UtilityClass;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@UtilityClass
class Paths {
    static final int MAX_QUERY_PARAMS = 100;

    /**
     * @throws IllegalArgumentException on invalid percent-encoding or control characters
     */
    static String decodeSegment(String raw) {
        String decoded = URLDecoder.decode(raw.replace("+", "%2B"), StandardCharsets.UTF_8);
        if (decoded.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            throw new IllegalArgumentException("Control character in path");
        }
        return decoded;
    }

    /**
     * @return the decoded segments of a path starting with {@code /}, empty for the root
     */
    static List<String> segments(String rawPath) {
        if (rawPath.equals("/")) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String raw : rawPath.substring(1).split("/", -1)) {
            result.add(decodeSegment(raw));
        }
        return result;
    }

    /**
     * @throws IllegalArgumentException on invalid percent-encoding or too many parameters
     */
    static Map<String, List<String>> parseQuery(String rawQuery) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return result;
        }
        String[] pairs = rawQuery.split("&");
        if (pairs.length > MAX_QUERY_PARAMS) {
            throw new IllegalArgumentException("Too many query parameters");
        }
        for (String pair : pairs) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String value = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            result.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
        }
        return result;
    }
}
