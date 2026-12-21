package ch.eneas.flips.http.internal;

import ch.eneas.flips.http.FlipsHttpPlugin;
import ch.eneas.flips.http.HttpHandler;
import ch.eneas.flips.http.HttpService;
import ch.eneas.flips.loader.api.Inject;
import ch.eneas.flips.loader.api.Injectable;
import ch.eneas.flips.loader.api.ProvideService;
import ch.eneas.flips.loader.api.Service;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;

import java.io.IOException;

@Injectable
@ProvideService(HttpService.class)
public class HttpServerService implements HttpService, Service, Listener {
    private final FlipsHttpPlugin plugin;
    private final Logger logger;
    private final Router router = new Router();
    private WebServer server;

    @Inject
    public HttpServerService(FlipsHttpPlugin plugin) {
        this.plugin = plugin;
        logger = plugin.getSLF4JLogger();
    }

    @Override
    public void startup() {
        plugin.saveDefaultConfig();
        HttpConfig config = HttpConfig.from(plugin.getConfig());
        if (!config.isLoopback()) {
            logger.warn("Listening on {} without TLS. Put a reverse proxy in front, see https://github.com/eneasinfanger/FlipsHttp/blob/master/README.md", config.bindAddress());
        }
        try {
            server = new WebServer(config, router, logger);
            logger.info("Listening on {}:{}", config.bindAddress(), server.port());
        } catch (IOException e) {
            logger.error("Could not listen on {}:{}, the HTTP server is not available", config.bindAddress(), config.port(), e);
        }
    }

    @Override
    public void shutdown() {
        if (server != null) {
            server.close();
            server = null;
        }
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent e) {
        router.unregisterAll(e.getPlugin());
    }

    @Override
    public void register(Plugin owner, String method, String path, HttpHandler handler) {
        router.register(owner, method, path, handler);
    }

    @Override
    public void unregisterAll(Plugin owner) {
        router.unregisterAll(owner);
    }

    @Override
    public boolean isRunning() {
        return server != null;
    }

    @Override
    public int getPort() {
        return server == null ? -1 : server.port();
    }
}
