package cc.irori.refixes.listener;

import cc.irori.refixes.config.impl.WatchdogRecoveryConfig;
import cc.irori.refixes.service.DefaultWorldCrashPolicy;
import cc.irori.refixes.util.Logs;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.Constants;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.HytaleServerConfig;
import com.hypixel.hytale.server.core.config.CrashRecoveryConfig;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.WorldCrashRecovery;
import com.hypixel.hytale.server.core.universe.world.events.AllWorldsLoadedEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.annotation.Nullable;

public final class CrashRecoveryNotice {

    public static final String SECTION = "Runtime.Recovery.Watchdog.";
    public static final String PENDING_FILE = "crash-recovery-notice.json";
    private static final String SETTING = SECTION + "AutoRestartWorlds";
    public static final String RECOMMENDED =
            "\"CrashRecovery\": {\"Mode\": \"Reload\", \"MaxAttempts\": 5, \"Fallback\": \"None\"}";

    private static final HytaleLogger LOGGER = Logs.logger();

    private final List<String> filter;
    private final Path pending;
    private final AtomicBoolean reported = new AtomicBoolean(false);

    public CrashRecoveryNotice(List<String> filter, Path pending) {
        this.filter = filter;
        this.pending = pending;
    }

    public record Loaded(String name, @Nullable CrashRecoveryConfig crashRecovery, boolean deleteOnRemove) {}

    public record Coverage(List<String> stranded, List<String> shutsDown, List<String> notLoaded) {}

    public static List<String> restartFilter(JsonElement root) {
        if (!(at(root, "Runtime", "Recovery", "Watchdog") instanceof JsonObject watchdog)) return null;
        JsonElement on = watchdog.get("AutoRestartWorlds");
        if (on == null || !on.isJsonPrimitive() || !on.getAsJsonPrimitive().isBoolean() || !on.getAsBoolean())
            return null;
        List<String> filter = new ArrayList<>();
        if (watchdog.get("AutoRestartingWorldFilter") instanceof JsonArray names) {
            for (JsonElement name : names) {
                if (name.isJsonPrimitive() && !name.getAsString().isBlank())
                    filter.add(name.getAsString().trim());
            }
        }
        return filter;
    }

    public static String[] stallWorlds(List<String> filter) {
        return filter.isEmpty() ? new String[] {"*"} : filter.toArray(String[]::new);
    }

    public static List<String> pending(Path file, @Nullable List<String> fromConfig) {
        if (fromConfig != null) {
            JsonArray names = new JsonArray();
            fromConfig.forEach(names::add);
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, names.toString());
            } catch (IOException e) {
                LOGGER.atWarning().withCause(e).log(
                        "Failed to save the pending %s notice to %s, it is shown only on this start", SETTING, file);
            }
            return fromConfig;
        }
        if (!Files.isRegularFile(file)) return null;
        try {
            List<String> filter = new ArrayList<>();
            for (JsonElement name :
                    JsonParser.parseString(Files.readString(file)).getAsJsonArray()) filter.add(name.getAsString());
            return filter;
        } catch (IOException | RuntimeException e) {
            LOGGER.atWarning().withCause(e).log("Failed to read the pending %s notice from %s", SETTING, file);
            return null;
        }
    }

    public static void shown(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LOGGER.atWarning().withCause(e).log(
                    "Failed to delete %s, so the %s notice is shown again at the next start", file, SETTING);
        }
    }

    public void registerEvents(JavaPlugin plugin) {
        plugin.getEventRegistry().register(AllWorldsLoadedEvent.class, event -> report());
    }

    public void registerService() {
        CompletableFuture<Void> universeReady = Universe.get().getUniverseReady();
        if (universeReady != null) universeReady.whenComplete((ignored, failure) -> report());
    }

    private void report() {
        if (!reported.compareAndSet(false, true)) return;
        HytaleServerConfig config = HytaleServer.get().getConfig();
        List<Loaded> loaded = new ArrayList<>();
        for (World world : Universe.get().getWorlds().values()) {
            WorldConfig worldConfig = world.getWorldConfig();
            loaded.add(new Loaded(world.getName(), worldConfig.getCrashRecovery(), worldConfig.isDeleteOnRemove()));
        }
        Coverage coverage = coverage(
                loaded,
                filter,
                config.getDefaults().getWorld(),
                WatchdogRecoveryConfig.get().getValue(WatchdogRecoveryConfig.SHUTDOWN_ON_DEFAULT_WORLD_CRASH),
                config.getDefaults().getCrashRecovery(),
                Constants.SINGLEPLAYER);
        LOGGER.atWarning().log("%s", line(coverage));
        shown(pending);
    }

    public static Coverage coverage(
            Collection<Loaded> loaded,
            List<String> filter,
            @Nullable String defaultWorld,
            boolean shutdownOnDefaultWorldCrash,
            CrashRecoveryConfig server,
            boolean singleplayer) {
        Set<String> stranded = new TreeSet<>();
        Set<String> shutsDown = new TreeSet<>();
        Set<String> notLoaded = new TreeSet<>(filter);
        for (Loaded world : loaded) {
            String name = world.name();
            boolean isDefault = name.equalsIgnoreCase(defaultWorld);
            boolean selected = filter.isEmpty()
                    ? !name.startsWith(InstancesPlugin.INSTANCE_PREFIX) && !(isDefault && shutdownOnDefaultWorldCrash)
                    : filter.stream().anyMatch(name::equalsIgnoreCase);
            notLoaded.removeIf(name::equalsIgnoreCase);
            if (!selected || world.deleteOnRemove()) continue;
            WorldCrashRecovery mode = DefaultWorldCrashPolicy.resolve(
                    world.crashRecovery(), isDefault, server, singleplayer, world.deleteOnRemove());
            if (mode == WorldCrashRecovery.None) stranded.add(name);
            else if (mode == WorldCrashRecovery.Shutdown
                    || DefaultWorldCrashPolicy.fallback(world.crashRecovery(), isDefault, server)
                            == WorldCrashRecovery.Shutdown) shutsDown.add(name);
        }
        return new Coverage(List.copyOf(stranded), List.copyOf(shutsDown), List.copyOf(notLoaded));
    }

    public static String line(Coverage coverage) {
        StringBuilder line = new StringBuilder("config.json: " + SETTING + " was on, but Refixes no longer restarts"
                + " crashed worlds. Hytale's crash recovery handles a crashed world by the CrashRecovery block in"
                + " that world's config.json in universe/worlds, and the default world without one by"
                + " Defaults.CrashRecovery in the server config.");
        if (!coverage.stranded().isEmpty())
            line.append(" These worlds now stay down after a crash: ")
                    .append(String.join(", ", coverage.stranded()))
                    .append('.');
        if (!coverage.shutsDown().isEmpty())
            line.append(" These worlds now shut down the whole server after a crash, at once or when their reloads"
                            + " run out: ")
                    .append(String.join(", ", coverage.shutsDown()))
                    .append('.');
        if (!coverage.notLoaded().isEmpty())
            line.append(" These worlds from AutoRestartingWorldFilter are not loaded, so their crash recovery was"
                            + " not checked: ")
                    .append(String.join(", ", coverage.notLoaded()))
                    .append('.');
        if (coverage.stranded().isEmpty()
                && coverage.shutsDown().isEmpty()
                && coverage.notLoaded().isEmpty())
            return line.append(" Every loaded world that the setting restarted is reloaded after a crash and does not"
                            + " shut down the server when its reloads run out")
                    .toString();
        return line.append(" To keep what AutoRestartWorlds did, up to 5 reloads and then only that world stays down,"
                        + " add ")
                .append(RECOMMENDED)
                .append(" to the config.json of each of them. A CrashRecovery block without Fallback shuts down the"
                        + " server after 3 failed reloads")
                .toString();
    }

    private static JsonElement at(JsonElement root, String... path) {
        JsonElement current = root;
        for (String part : path) {
            if (!(current instanceof JsonObject object)) return null;
            current = object.get(part);
        }
        return current;
    }
}
