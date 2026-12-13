package local.hyinit.verify;

import com.hypixel.hytale.common.plugin.PluginIdentifier;
import com.hypixel.hytale.server.core.HytaleServer;
import java.util.Set;

public final class PluginManifestRegression {
    private static final Set<String> BROKEN = Set.of("NoGroup", "BadField", "BadPackNoGroup");

    private PluginManifestRegression() {}

    public static void assertPatched(HytaleServer server) {
        var manager = server.getPluginManager();
        for (var plugin : manager.getPlugins()) {
            if (BROKEN.contains(plugin.getIdentifier().getName())) {
                throw new AssertionError("A plugin with a broken manifest was loaded: " + plugin.getIdentifier());
            }
        }
        boolean loaded;
        try {
            loaded = manager.load(new PluginIdentifier("LocalVerification", "NotInstalled"));
        } catch (RuntimeException e) {
            throw new AssertionError("A runtime plugin load threw on a broken manifest in mods", e);
        }
        if (loaded) throw new AssertionError("A plugin that does not exist was loaded");
        System.out.println("[LocalVerify] Plugin manifest regression PASS");
    }
}
