package cc.irori.refixes.service;

import cc.irori.refixes.config.impl.WatchdogConfig;
import cc.irori.refixes.config.impl.WatchdogRecoveryConfig;
import cc.irori.refixes.jfr.RefixesEvents;
import cc.irori.refixes.util.Logs;
import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.Constants;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.HytaleServerConfig;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.Options;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.events.AllWorldsLoadedEvent;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import javax.annotation.Nullable;

public class WatchdogService {

    private static final long ALERT_REPEAT_MS = 60_000L;
    private static final HytaleLogger LOGGER = Logs.logger();

    private final AtomicLong defaultWorldResponse = new AtomicLong(System.currentTimeMillis());
    private final AtomicBoolean armed = new AtomicBoolean();
    private final StallTracker<World> stalls = new StallTracker<>();

    private volatile boolean stopped;
    private Thread watchdogThread;
    private World lastDefaultWorld;
    private volatile boolean defaultWorldDown;
    private volatile long deferredSince;
    private long lastAlertAt;

    private volatile State state = State.ACTIVATING;

    public State getState() {
        return state;
    }

    public void registerService() {
        CompletableFuture<Void> universeReady = Universe.get().getUniverseReady();
        if (universeReady != null) {
            universeReady.whenComplete((ignored, failure) -> arm());
        } else {
            LOGGER.atInfo().log("Server watchdog will start once all worlds have loaded");
        }
    }

    public void registerEvents(JavaPlugin plugin) {
        plugin.getEventRegistry().register(AllWorldsLoadedEvent.class, event -> arm());
    }

    private void arm() {
        if (stopped || !armed.compareAndSet(false, true)) {
            return;
        }
        lastDefaultWorld = Universe.get().getDefaultWorld();
        defaultWorldResponse.set(System.currentTimeMillis());
        start();
    }

    public synchronized void unregisterService() {
        stopped = true;
        LOGGER.atInfo().log("Stopping server watchdog");
        if (watchdogThread != null
                && !(HytaleServer.get().isShuttingDown()
                        && WatchdogRecoveryConfig.get().getValue(WatchdogRecoveryConfig.HALT_ON_SHUTDOWN_TIMEOUT))) {
            watchdogThread.interrupt();
        }
    }

    private synchronized void start() {
        if (stopped) return;
        String worldName = lastDefaultWorld != null ? lastDefaultWorld.getName() : "<not loaded>";
        LOGGER.atInfo().log("Starting server watchdog (default world: %s)", worldName);
        watchdogThread = new Thread(this::runWatchdog, "Refixes-Watchdog");
        watchdogThread.setDaemon(true);
        watchdogThread.start();
    }

    private void runWatchdog() {
        state = State.ACTIVATING;

        try {
            int delay = WatchdogConfig.get().getValue(WatchdogConfig.ACTIVATION_DELAY_MS);
            double seconds = (double) delay / 1000;
            LOGGER.atInfo().log("Watchdog will activate in %.2f seconds", seconds);
            Thread.sleep(delay);

            state = State.RUNNING;
            LOGGER.atInfo().log("Watchdog running");

            while (true) {
                if (watchForServerShutdown()) return;

                // Send request -> wait -> check response
                requestDefaultWorldResponse();
                requestStallResponses();
                Thread.sleep(5000);
                if (watchForServerShutdown()) return;
                watchForDefaultWorld();
                watchForStalledWorlds();
            }
        } catch (InterruptedException e) {
            LOGGER.atFine().withCause(e).log("Watchdog thread was interrupted");
        } catch (Throwable t) {
            LOGGER.atSevere().withCause(t).log("Watchdog encountered an error, restarting");
            start();
        }
    }

    private void requestDefaultWorldResponse() throws InterruptedException {
        if (!WatchdogConfig.get().getValue(WatchdogConfig.ENABLED)
                && !WatchdogRecoveryConfig.get().getValue(WatchdogRecoveryConfig.SHUTDOWN_ON_DEFAULT_WORLD_CRASH)) {
            return;
        }

        World world = Universe.get().getDefaultWorld();
        if (world == null && Options.isBare()) {
            return;
        }
        defaultWorldDown = world == null || !world.isAlive();
        long deferral = hytaleReloadMillis(world != null ? world : lastDefaultWorld);
        long now = System.currentTimeMillis();
        Verdict verdict = assess(!defaultWorldDown, !defaultWorldDown && world.isStarted(), deferral, now);
        if (verdict == Verdict.RELOADING || verdict == Verdict.DOWN) {
            String reason = defaultWorldDown
                    ? "Default world " + (world != null ? world.getName() + " " : "") + "is not alive."
                    : "Default world " + world.getName() + " was loaded again but did not start.";
            report(reason, null, verdict, deferral);
            return;
        }
        if (lastDefaultWorld != world) {
            LOGGER.atInfo().log("Default world changed to %s (%d)", world.getName(), world.hashCode());
            defaultWorldResponse.set(now);
            lastDefaultWorld = world;
        }

        if (verdict == Verdict.STARTING) {
            defaultWorldResponse.set(now);
            return;
        }

        try {
            world.execute(() -> responded(System.currentTimeMillis()));
        } catch (Exception e) {
            report(
                    "World " + world.getName() + " was unable to accept tasks. The world may have been crashed.",
                    e,
                    window(deferral, now),
                    deferral);
        }
    }

    Verdict assess(boolean alive, boolean started, long deferral, long now) {
        if (!alive) return window(deferral, now);
        if (started) return Verdict.RUNNING;
        if (deferredSince == 0) return Verdict.STARTING;
        return window(deferral, now) == Verdict.RELOADING ? Verdict.STARTING : Verdict.DOWN;
    }

    void responded(long now) {
        defaultWorldResponse.set(now);
        deferredSince = 0;
    }

    private Verdict window(long deferral, long now) {
        if (deferral < 0) return Verdict.DOWN;
        if (deferredSince == 0) deferredSince = now;
        return now - deferredSince <= deferral ? Verdict.RELOADING : Verdict.DOWN;
    }

    private void report(String reason, @Nullable Throwable cause, Verdict verdict, long deferral)
            throws InterruptedException {
        if (verdict == Verdict.RELOADING) {
            alert(reason, cause, true);
            return;
        }
        if (deferral >= 0) {
            reason += " Hytale's crash recovery did not bring it back within " + deferral / 1000 + " seconds.";
        }
        alert(reason, cause, false);
    }

    private static long hytaleReloadMillis(@Nullable World world) {
        if (world == null) return -1;
        HytaleServerConfig config = HytaleServer.get().getConfig();
        if (config == null) return -1;
        String defaultWorld = config.getDefaults().getWorld();
        if (defaultWorld == null || !defaultWorld.equalsIgnoreCase(world.getName())) return -1;
        WorldConfig worldConfig = world.getWorldConfig();
        return DefaultWorldCrashPolicy.deferralMillis(
                worldConfig.getCrashRecovery(),
                config.getDefaults().getCrashRecovery(),
                Constants.SINGLEPLAYER,
                worldConfig.isDeleteOnRemove(),
                WatchdogConfig.get().getValue(WatchdogConfig.THREAD_TIMEOUT_MS));
    }

    private void watchForDefaultWorld() throws InterruptedException {
        if (!WatchdogConfig.get().getValue(WatchdogConfig.ENABLED)
                && !WatchdogRecoveryConfig.get().getValue(WatchdogRecoveryConfig.SHUTDOWN_ON_DEFAULT_WORLD_CRASH)) {
            return;
        }

        if (lastDefaultWorld == null || defaultWorldDown) {
            return;
        }

        long elapsed = System.currentTimeMillis() - defaultWorldResponse.get();
        if (elapsed > WatchdogConfig.get().getValue(WatchdogConfig.THREAD_TIMEOUT_MS)) {
            alert("World " + lastDefaultWorld.getName() + " did not respond for " + (elapsed / 1000) + " seconds.");
        }
    }

    private void requestStallResponses() {
        String[] selection = WatchdogConfig.get().getValue(WatchdogConfig.STALL_WORLDS);
        if (selection.length == 0) {
            stalls.retain(Set.of());
            return;
        }
        HytaleServerConfig config = HytaleServer.get().getConfig();
        String defaultWorld = config != null ? config.getDefaults().getWorld() : null;
        long now = System.currentTimeMillis();
        Set<World> watched = new HashSet<>();
        for (World world : Universe.get().getWorlds().values()) {
            if (!world.isStarted() || !stallWatched(world.getName(), selection, defaultWorld)) continue;
            watched.add(world);
            stalls.expect(world, now);
            try {
                world.execute(() -> stalls.responded(world, System.currentTimeMillis()));
            } catch (RuntimeException ignored) {
            }
        }
        stalls.retain(watched);
    }

    static boolean stallWatched(String name, String[] selection, @Nullable String defaultWorld) {
        if (name.equalsIgnoreCase(defaultWorld)) return false;
        for (String selected : selection) {
            String trimmed = selected.trim();
            if (trimmed.equals("*")
                    ? !name.startsWith(InstancesPlugin.INSTANCE_PREFIX)
                    : trimmed.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private void watchForStalledWorlds() {
        long timeout = WatchdogConfig.get().getValue(WatchdogConfig.THREAD_TIMEOUT_MS);
        for (var stall : stalls.stalled(System.currentTimeMillis(), timeout).entrySet()) {
            World world = stall.getKey();
            if (!world.isAlive()) continue;
            String reason = "World " + world.getName() + " did not respond for " + stall.getValue() / 1000
                    + " seconds. The watchdog only reports it, neither Refixes nor Hytale restarts a stalled world.";
            LOGGER.atSevere().log("%s", reason);
            RefixesEvents.action("Watchdog", reason);
            dumpThreads(world.getName());
        }
    }

    static final class StallTracker<K> {
        private final Map<K, Long> responses = new ConcurrentHashMap<>();

        void expect(K key, long now) {
            responses.putIfAbsent(key, now);
        }

        void responded(K key, long now) {
            responses.computeIfPresent(key, (ignored, last) -> now);
        }

        void retain(Set<K> keys) {
            responses.keySet().retainAll(keys);
        }

        Map<K, Long> stalled(long now, long timeout) {
            Map<K, Long> stalled = new LinkedHashMap<>();
            for (var entry : responses.entrySet()) {
                long elapsed = now - entry.getValue();
                if (elapsed > timeout && responses.replace(entry.getKey(), entry.getValue(), now))
                    stalled.put(entry.getKey(), elapsed);
            }
            return stalled;
        }
    }

    private void alert(String reason) throws InterruptedException {
        alert(reason, null, false);
    }

    private void alert(String reason, @Nullable Throwable cause, boolean hytaleReloads) throws InterruptedException {
        boolean shutdown =
                WatchdogRecoveryConfig.get().getValue(WatchdogRecoveryConfig.SHUTDOWN_ON_DEFAULT_WORLD_CRASH);
        long now = System.currentTimeMillis();
        boolean repeat = lastAlertAt != 0 && defaultWorldResponse.get() < lastAlertAt;
        if (repeat && now - lastAlertAt < ALERT_REPEAT_MS && (!shutdown || hytaleReloads)) {
            return;
        }
        lastAlertAt = now;
        LOGGER.atSevere().log("========== WATCHDOG ALERT ==========");
        LOGGER.atSevere().withCause(cause).log("Reason: %s", reason);
        RefixesEvents.action("Watchdog", reason);
        if (WatchdogConfig.get().getValue(WatchdogConfig.ENABLED)) dumpThreads();
        if (!shutdown) return;
        if (hytaleReloads) {
            LOGGER.atWarning().log(
                    "Hytale's crash recovery reloads the default world, so the watchdog does not shut down the server");
            return;
        }
        LOGGER.atSevere().log("Shutting down the server after watchdog alert");

        Thread.sleep(5000);
        HytaleServer.get()
                .shutdownServer(ShutdownReason.CRASH.withMessage(Message.raw("Watchdog triggered a shutdown")));
        handleShutdownTimeout();
    }

    private static boolean watchForServerShutdown() throws InterruptedException {
        if (HytaleServer.get().isShuttingDown()) {
            LOGGER.atInfo().log("Server shutdown detected");
            handleShutdownTimeout();
            return true;
        }
        return false;
    }

    private static void dumpThreads() {
        dumpThreads(null);
    }

    private static void dumpThreads(@Nullable String worldName) {
        boolean dumpAllThreads = WatchdogConfig.get().getValue(WatchdogConfig.DUMP_ALL_THREADS);

        Thread.getAllStackTraces().forEach((thread, stackTrace) -> {
            if (dumpAllThreads
                    || (worldName == null && thread.getName().startsWith("WorldThread"))
                    || (worldName != null && thread.getName().equals("WorldThread - " + worldName))) {
                LOGGER.atSevere().log("Thread: %s (ID: %d):", thread.getName(), thread.getId());
                for (StackTraceElement element : stackTrace) {
                    LOGGER.atSevere().log("    at %s", element.toString());
                }
            }
        });
    }

    private static void handleShutdownTimeout() throws InterruptedException {
        WatchdogRecoveryConfig config = WatchdogRecoveryConfig.get();
        if (!config.getValue(WatchdogRecoveryConfig.HALT_ON_SHUTDOWN_TIMEOUT)) {
            return;
        }
        Thread.sleep(config.getValue(WatchdogRecoveryConfig.SHUTDOWN_TIMEOUT_MS));
        LOGGER.atSevere().log("Shutdown cannot proceed. Forcing exit.");
        Runtime.getRuntime().halt(1);
    }

    public enum State {
        ACTIVATING,
        RUNNING
    }

    enum Verdict {
        RUNNING,
        STARTING,
        RELOADING,
        DOWN
    }
}
