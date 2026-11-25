package ch.eneas.flips.http;

import ch.eneas.flips.loader.api.FlipsLoader;
import ch.eneas.flips.loader.api.Injectable;
import org.bukkit.plugin.java.JavaPlugin;

@Injectable
public final class FlipsHttpPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        FlipsLoader.initPlugin(this);
    }

    @Override
    public void onDisable() {
        FlipsLoader.deinitPlugin(this);
    }
}
