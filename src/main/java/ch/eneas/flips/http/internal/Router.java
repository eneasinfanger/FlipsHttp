package ch.eneas.flips.http.internal;

import ch.eneas.flips.http.HttpHandler;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

final class Router {
    private static final Pattern PARAM_NAME = Pattern.compile("[A-Za-z0-9_]+");

    sealed interface Result {
    }

    record Found(HttpHandler handler, Map<String, String> pathParams) implements Result {
    }

    record NotFound() implements Result {
    }

    record MethodNotAllowed(Set<String> allowed) implements Result {
    }

    private record Segment(String literal, String param, boolean wildcard) {
    }

    private record Route(Object owner, String method, String pattern, List<Segment> segments, HttpHandler handler) {
        int specificity() {
            return (int) segments.stream().filter(s -> s.literal != null).count();
        }

        Map<String, String> match(List<String> path) {
            Map<String, String> params = new HashMap<>();
            for (int i = 0; i < segments.size(); i++) {
                Segment s = segments.get(i);
                if (s.wildcard) {
                    params.put("*", String.join("/", path.subList(Math.min(i, path.size()), path.size())));
                    return params;
                }
                if (i >= path.size()) {
                    return null;
                }
                if (s.literal != null) {
                    if (!s.literal.equals(path.get(i))) {
                        return null;
                    }
                } else {
                    params.put(s.param, path.get(i));
                }
            }
            return segments.size() == path.size() ? params : null;
        }
    }

    private final List<Route> routes = new CopyOnWriteArrayList<>();

    synchronized void register(Object owner, String method, String pattern, HttpHandler handler) {
        Objects.requireNonNull(handler, "handler");
        if (method.isEmpty() || !method.equals(method.toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("The method must be upper case: " + method);
        }
        if (routes.stream().anyMatch(r -> r.method.equals(method) && r.pattern.equals(pattern))) {
            throw new IllegalArgumentException("Route already registered: " + method + " " + pattern);
        }
        routes.add(new Route(owner, method, pattern, parsePattern(pattern), handler));
    }

    synchronized void unregisterAll(Object owner) {
        routes.removeIf(r -> r.owner == owner);
    }

    /**
     * @throws IllegalArgumentException if the path has invalid encoding
     */
    Result match(String method, String rawPath) {
        List<String> path = Paths.segments(rawPath);
        Found found = find(method, path);
        if (found == null && method.equals("HEAD")) {
            found = find("GET", path);
        }
        if (found != null) {
            return found;
        }
        Set<String> allowed = new TreeSet<>();
        for (Route r : routes) {
            if (r.match(path) != null) {
                allowed.add(r.method);
                if (r.method.equals("GET")) {
                    allowed.add("HEAD");
                }
            }
        }
        return allowed.isEmpty() ? new NotFound() : new MethodNotAllowed(allowed);
    }

    private Found find(String method, List<String> path) {
        Route best = null;
        Map<String, String> bestParams = null;
        for (Route r : routes) {
            if (!r.method.equals(method)) {
                continue;
            }
            Map<String, String> params = r.match(path);
            if (params != null && (best == null || r.specificity() > best.specificity())) {
                best = r;
                bestParams = params;
            }
        }
        return best == null ? null : new Found(best.handler, bestParams);
    }

    private static List<Segment> parsePattern(String pattern) {
        if (!pattern.startsWith("/")) {
            throw new IllegalArgumentException("The path must start with /: " + pattern);
        }
        if (pattern.equals("/")) {
            return List.of();
        }
        String[] parts = pattern.substring(1).split("/", -1);
        List<Segment> result = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.equals("*")) {
                if (i != parts.length - 1) {
                    throw new IllegalArgumentException("* is only allowed as the last segment: " + pattern);
                }
                result.add(new Segment(null, null, true));
            } else if (part.startsWith("{") && part.endsWith("}") && part.length() > 2) {
                String name = part.substring(1, part.length() - 1);
                if (!PARAM_NAME.matcher(name).matches() || !names.add(name)) {
                    throw new IllegalArgumentException("Invalid or duplicate parameter in " + pattern);
                }
                result.add(new Segment(null, name, false));
            } else if (part.isEmpty() || part.contains("{") || part.contains("}") || part.contains("*")) {
                throw new IllegalArgumentException("Invalid segment '" + part + "' in " + pattern);
            } else {
                result.add(new Segment(part, null, false));
            }
        }
        return result;
    }
}
