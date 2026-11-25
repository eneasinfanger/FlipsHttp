package ch.eneas.flips.http;

import org.bukkit.plugin.Plugin;

/**
 * The shared HTTP server. Get it from Bukkit's {@code ServicesManager}, declare {@code depend: [FlipsHttp]} and use
 * FlipsHttp with {@code provided} scope.
 * <p>
 * A route path is made of segments separated by {@code /}. A segment is either a literal, a parameter
 * {@code {name}} or, as the last segment, {@code *} which matches the rest of the path. Literals win over
 * parameters. Parameter values are percent-decoded and may therefore contain a {@code /}, so never use one as a file
 * path without checking it.
 * <p>
 * {@code HEAD} requests are answered by the {@code GET} route if there is no {@code HEAD} route.
 */
public interface HttpService {
    /**
     * Registers a route. It is removed when the owner is disabled or by {@link #unregisterAll(Plugin)}.
     *
     * @throws IllegalArgumentException if the path is invalid or the method and path are already registered
     */
    void register(Plugin owner, String method, String path, HttpHandler handler);

    default void get(Plugin owner, String path, HttpHandler handler) {
        register(owner, "GET", path, handler);
    }

    default void post(Plugin owner, String path, HttpHandler handler) {
        register(owner, "POST", path, handler);
    }

    /**
     * Removes all routes of the plugin.
     */
    void unregisterAll(Plugin owner);

    /**
     * @return whether the server is listening. It is not, e.g. when the port is already in use.
     */
    boolean isRunning();

    /**
     * @return the port the server listens on, or -1 if it is not running
     */
    int getPort();
}
