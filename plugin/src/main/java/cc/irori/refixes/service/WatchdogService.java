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
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;

public class WatchdogService {
    private static final long ALERT_REPEAT_MS = 60_000L;
    private static final long CLOCK_ORIGIN = System.nanoTime() - TimeUnit.MILLISECONDS.toNanos(1);
    private static final HytaleLogger LOGGER = Logs.logger();

    private final Heartbeats<World> heartbeats = new Heartbeats<>(WatchdogService::uptimeMillis);
    private final ThreadDumps dumps = new ThreadDumps(Thread::getAllStackTraces);
    private final AtomicBoolean armed = new AtomicBoolean();

    private volatile boolean stopped;
    private Thread watchdogThread;
    private World lastDefaultWorld;
    private volatile boolean defaultWorldDown;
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

    private static long uptimeMillis() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - CLOCK_ORIGIN);
    }

    private void arm() {
        if (stopped || !armed.compareAndSet(false, true)) {
            return;
        }
        lastDefaultWorld = Universe.get().getDefaultWorld();
        heartbeats.defaultResponse = uptimeMillis();
        start();
    }

    public synchronized void unregisterService() {
        stopped = true;
        heartbeats.stop();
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

            dumps.beginBatch();
            while (true) {
                if (watchForServerShutdown()) return;

                requestDefaultWorldResponse();
                requestStallResponses();
                heartbeats.finishPoll();
                dumps.dump(false);
                Thread.sleep(5000);
                if (watchForServerShutdown()) return;
                dumps.beginBatch();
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
            heartbeats.forgetDefault();
            return;
        }

        World world = Universe.get().getDefaultWorld();
        if (world == null && Options.isBare()) {
            heartbeats.forgetDefault();
            return;
        }
        defaultWorldDown = world == null || !world.isAlive();
        long deferral = hytaleReloadMillis(world != null ? world : lastDefaultWorld);
        long now = uptimeMillis();
        Verdict verdict = heartbeats.assess(
                lastDefaultWorld,
                defaultWorldDown ? null : world,
                !defaultWorldDown && world.isStarted(),
                deferral,
                now);
        if (verdict == Verdict.RELOADING || verdict == Verdict.DOWN) {
            String reason = defaultWorldDown
                    ? "Default world " + (world != null ? world.getName() + " " : "") + "is not alive."
                    : "Default world " + world.getName() + " was loaded again but did not start.";
            report(reason, null, verdict, deferral);
            return;
        }
        if (lastDefaultWorld != world) {
            LOGGER.atInfo().log("Default world changed to %s (%d)", world.getName(), world.hashCode());
            lastDefaultWorld = world;
        }

        if (verdict == Verdict.STARTING) return;

        try {
            heartbeats.expect(world, now);
        } catch (RuntimeException e) {
            report(
                    "World " + world.getName() + " was unable to accept tasks. The world may have been crashed.",
                    e,
                    heartbeats.window(deferral, now),
                    deferral);
        }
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

        if (lastDefaultWorld == null || defaultWorldDown || Universe.get().getDefaultWorld() != lastDefaultWorld) {
            return;
        }

        long elapsed = uptimeMillis() - heartbeats.defaultResponse;
        if (elapsed > WatchdogConfig.get().getValue(WatchdogConfig.THREAD_TIMEOUT_MS)) {
            alert("World " + lastDefaultWorld.getName() + " did not respond for " + (elapsed / 1000) + " seconds.");
        }
    }

    private void requestStallResponses() {
        String[] selection = WatchdogConfig.get().getValue(WatchdogConfig.STALL_WORLDS);
        if (selection.length == 0) return;
        HytaleServerConfig config = HytaleServer.get().getConfig();
        String defaultWorld = config != null ? config.getDefaults().getWorld() : null;
        long now = uptimeMillis();
        for (World world : Universe.get().getWorlds().values()) {
            if (!world.isStarted() || !stallWatched(world.getName(), selection, defaultWorld)) continue;
            try {
                heartbeats.expect(world, now);
            } catch (RuntimeException ignored) {
            }
        }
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
        for (var stall : heartbeats.stalled(uptimeMillis(), timeout).entrySet()) {
            World world = stall.getKey();
            if (!world.isAlive() || Universe.get().getWorld(world.getName()) != world) continue;
            String reason = "World " + world.getName() + " did not respond for " + stall.getValue() / 1000
                    + " seconds. The watchdog only reports it, neither Refixes nor Hytale restarts a stalled world.";
            LOGGER.atSevere().log("%s", reason);
            RefixesEvents.action("Watchdog", reason);
            dumps.include(world.getName());
        }
    }

    static final class Heartbeats<K extends Executor> {
        private final Map<K, Probe> probes = new IdentityHashMap<>();
        private final LongSupplier clock;
        private K defaultWorld;
        private volatile long defaultResponse;
        private long deferredSince;
        private boolean stopped;

        Heartbeats(LongSupplier clock) {
            this.clock = clock;
        }

        synchronized Verdict assess(@Nullable K previous, @Nullable K alive, boolean started, long deferral, long now) {
            if (alive == null || !started) forgetDefault();
            if (alive == null) return window(deferral, now);
            if (started) {
                if (alive != previous) defaultResponse = now;
                if (!stopped) defaultWorld = alive;
                return Verdict.RUNNING;
            }
            if (deferredSince != 0 && window(deferral, now) == Verdict.DOWN) return Verdict.DOWN;
            defaultResponse = now;
            return Verdict.STARTING;
        }

        synchronized Verdict window(long deferral, long now) {
            if (deferral < 0) return Verdict.DOWN;
            if (deferredSince == 0) deferredSince = now;
            return now - deferredSince <= deferral ? Verdict.RELOADING : Verdict.DOWN;
        }

        synchronized void forgetDefault() {
            if (defaultWorld != null) probes.remove(defaultWorld);
            defaultWorld = null;
        }

        synchronized void expect(K world, long now) {
            if (stopped) return;
            Probe probe = probes.get(world);
            if (probe == null) {
                probe = new Probe(world, now);
                probes.put(world, probe);
            }
            probe.watched = true;
            if (probe.pending) return;
            probe.pending = true;
            try {
                world.execute(probe);
            } catch (RuntimeException failure) {
                probe.pending = false;
                throw failure;
            }
        }

        synchronized void finishPoll() {
            var iterator = probes.values().iterator();
            while (iterator.hasNext()) {
                Probe probe = iterator.next();
                if (!probe.watched) iterator.remove();
                probe.watched = false;
            }
        }

        synchronized void stop() {
            stopped = true;
            defaultWorld = null;
            probes.clear();
        }

        synchronized Map<K, Long> stalled(long now, long timeout) {
            Map<K, Long> stalled = Map.of();
            for (Probe probe : probes.values()) {
                if (probe.world == defaultWorld) continue;
                long elapsed = now - probe.lastResponse;
                if (elapsed > timeout) {
                    if (stalled.isEmpty()) stalled = new IdentityHashMap<>();
                    stalled.put(probe.world, elapsed);
                    probe.lastResponse = now;
                }
            }
            return stalled;
        }

        private final class Probe implements Runnable {
            final K world;
            long lastResponse;
            boolean watched;
            boolean pending;

            Probe(K world, long now) {
                this.world = world;
                this.lastResponse = now;
            }

            @Override
            public void run() {
                synchronized (Heartbeats.this) {
                    if (probes.get(world) != this) return;
                    lastResponse = clock.getAsLong();
                    pending = false;
                    if (world == defaultWorld) {
                        defaultResponse = lastResponse;
                        deferredSince = 0;
                    }
                }
            }
        }
    }

    private void alert(String reason) throws InterruptedException {
        alert(reason, null, false);
    }

    private void alert(String reason, @Nullable Throwable cause, boolean hytaleReloads) throws InterruptedException {
        boolean shutdown =
                WatchdogRecoveryConfig.get().getValue(WatchdogRecoveryConfig.SHUTDOWN_ON_DEFAULT_WORLD_CRASH);
        long now = uptimeMillis();
        boolean repeat = lastAlertAt != 0 && heartbeats.defaultResponse < lastAlertAt;
        if (repeat && now - lastAlertAt < ALERT_REPEAT_MS && (!shutdown || hytaleReloads)) {
            return;
        }
        lastAlertAt = now;
        LOGGER.atSevere().log("========== WATCHDOG ALERT ==========");
        LOGGER.atSevere().withCause(cause).log("Reason: %s", reason);
        RefixesEvents.action("Watchdog", reason);
        if (WatchdogConfig.get().getValue(WatchdogConfig.ENABLED)) dumps.dump(true);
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

    static final class ThreadDumps {
        private final Supplier<Map<Thread, StackTraceElement[]>> snapshot;
        private final Set<String> stalledThreads = new HashSet<>();
        private boolean dumped;

        ThreadDumps(Supplier<Map<Thread, StackTraceElement[]>> snapshot) {
            this.snapshot = snapshot;
        }

        void beginBatch() {
            dumped = false;
            stalledThreads.clear();
        }

        void include(String worldName) {
            if (!dumped) stalledThreads.add("WorldThread - " + worldName);
        }

        void dump(boolean allWorlds) {
            if (dumped || (!allWorlds && stalledThreads.isEmpty())) return;
            dumped = true;
            boolean allThreads = WatchdogConfig.get().getValue(WatchdogConfig.DUMP_ALL_THREADS);
            snapshot.get().forEach((thread, stackTrace) -> {
                String name = thread.getName();
                if (allThreads || (allWorlds ? name.startsWith("WorldThread") : stalledThreads.contains(name))) {
                    LOGGER.atSevere().log("Thread: %s (ID: %d):", name, thread.getId());
                    for (StackTraceElement element : stackTrace) {
                        LOGGER.atSevere().log("    at %s", element.toString());
                    }
                }
            });
        }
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
