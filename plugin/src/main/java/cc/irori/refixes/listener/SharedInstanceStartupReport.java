package cc.irori.refixes.listener;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.util.RefixesScheduler;
import cc.irori.refixes.early.util.SharedInstanceConstants;
import cc.irori.refixes.early.util.SharedInstancePrefixes;
import cc.irori.refixes.util.Logs;
import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.events.AllWorldsLoadedEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

public final class SharedInstanceStartupReport {

    private static final HytaleLogger LOGGER = Logs.logger();

    private final AtomicBoolean reported = new AtomicBoolean(false);

    public record Line(boolean warning, String text) {}

    public void registerEvents(JavaPlugin plugin) {
        plugin.getEventRegistry().register(AllWorldsLoadedEvent.class, event -> {
            if (reported.compareAndSet(false, true)) RefixesScheduler.get().execute(this::report);
        });
    }

    private void report() {
        try {
            Set<String> assets = new TreeSet<>();
            Set<String> keyed = new HashSet<>();
            for (String asset : InstancesPlugin.get().getInstanceAssets()) {
                if (assets.add(asset) && hasInstanceKey(asset)) keyed.add(asset);
            }
            Path worlds = Universe.get().getWorldsPath();
            for (Line line : lines(
                    assets,
                    keyed,
                    EarlyOptions.SHARED_INSTANCES_INCLUDED_PREFIXES.get(),
                    EarlyOptions.SHARED_INSTANCES_EXCLUDED_PREFIXES.get(),
                    folder -> Files.isDirectory(worlds.resolve(folder)))) {
                (line.warning() ? LOGGER.atWarning() : LOGGER.atInfo()).log("%s", line.text());
            }
        } catch (Exception e) {
            LOGGER.atWarning().withCause(e).log("Could not list the shared instance assets");
        }
    }

    private static boolean hasInstanceKey(String name) {
        Path config = InstancesPlugin.getInstanceAssetPath(name).resolve(InstancesPlugin.CONFIG_FILENAME);
        InstanceWorldConfig instance =
                InstanceWorldConfig.get(WorldConfig.load(config).join());
        return instance != null && instance.getInstanceKey() != null;
    }

    public static List<Line> lines(
            Collection<String> installed,
            Set<String> keyedInstalled,
            String[] included,
            String[] excluded,
            Predicate<String> savedWorld) {
        List<Line> lines = new ArrayList<>();
        Set<String> assets = new TreeSet<>();
        for (String asset : installed) assets.add(SharedInstancePrefixes.normalize(asset));
        Set<String> keyed = new HashSet<>();
        for (String asset : keyedInstalled) keyed.add(SharedInstancePrefixes.normalize(asset));
        Set<String> shared = new TreeSet<>();
        for (String asset : assets) {
            if (!keyed.contains(asset) && SharedInstancePrefixes.isShared(asset, included, excluded)) shared.add(asset);
        }
        lines.add(
                new Line(false, "Shared instance assets: " + (shared.isEmpty() ? "none" : String.join(", ", shared))));
        Set<String> excludedEntries = entries(excluded);
        for (String entry : entries(included)) {
            if (excludedEntries.contains(entry)) {
                lines.add(new Line(
                        true,
                        "Shared instance prefix \"" + entry + "\" is in both IncludedPrefixes and ExcludedPrefixes,"
                                + " so it shares nothing"));
            }
            if (assets.stream().noneMatch(asset -> asset.startsWith(entry))) {
                lines.add(
                        new Line(true, "IncludedPrefixes entry \"" + entry + "\" matches no installed instance asset"));
            }
        }
        Set<String> sharedFolders = new HashSet<>();
        for (String asset : shared) sharedFolders.add(folder(asset));
        Set<String> unused = new TreeSet<>();
        for (String asset : assets) {
            String folder = folder(asset);
            if (!shared.contains(asset)
                    && !keyed.contains(asset)
                    && !sharedFolders.contains(folder)
                    && unused.add(folder)
                    && savedWorld.test(folder)) {
                lines.add(new Line(
                        false,
                        "Saved shared world " + folder + " of " + asset
                                + " is kept but unused by new spawns because the SharedInstances prefixes no longer"
                                + " share it"));
            }
        }
        return lines;
    }

    private static String folder(String asset) {
        return SharedInstanceConstants.SHARED_INSTANCE_PREFIX + InstancesPlugin.safeName(asset);
    }

    private static Set<String> entries(String[] prefixes) {
        Set<String> entries = new TreeSet<>();
        for (String prefix : prefixes) {
            if (prefix != null) entries.add(SharedInstancePrefixes.normalize(prefix));
        }
        return entries;
    }
}
