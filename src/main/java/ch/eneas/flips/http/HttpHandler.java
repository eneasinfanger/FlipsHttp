package ch.eneas.flips.http;

/**
 * Handles a request. Handlers run on virtual threads, never on the main server thread, so use the Bukkit scheduler
 * to touch the world or players. Thrown exceptions are logged and answered with a generic {@code 500}.
 */
@FunctionalInterface
public interface HttpHandler {
    HttpResponse handle(HttpRequest request) throws Exception;
}
