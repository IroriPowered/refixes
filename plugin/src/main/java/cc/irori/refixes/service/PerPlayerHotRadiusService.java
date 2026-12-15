package cc.irori.refixes.service;

import cc.irori.refixes.config.impl.PerPlayerHotRadiusConfig;
import cc.irori.refixes.early.accessor.ServerViewRadiusAccess;
import cc.irori.refixes.jfr.RefixesEvents;
import cc.irori.refixes.util.Early;
import cc.irori.refixes.util.EntityViewRadius;
import cc.irori.refixes.util.HeapPressureMonitor;
import cc.irori.refixes.util.Logs;
import cc.irori.refixes.util.PlayerRadiusRevisions;
import cc.irori.refixes.util.ServiceLoop;
import cc.irori.refixes.util.TpsUtil;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.HytaleServerConfig;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

public class PerPlayerHotRadiusService {
    private static final HytaleLogger LOGGER = Logs.logger();

    private static final int MEMORY_VIEW_INCREASE_STEP = 1;
    private static final int RADIUS_INCREASE_STEP = 1;
    private static final LongAdder CHANGED = RefixesEvents.counter("PerPlayerHotRadius players changed");

    private ServiceLoop task;
    private Object registration;
    private final Map<ChunkTracker, ManagedRadius> managedRadii = new ConcurrentHashMap<>();
    private final Map<World, WorldTarget> worldTargets = new ConcurrentHashMap<>();
    private volatile int currentTargetRadius;
    private volatile IdlePlayerService idlePlayerService;
    private AutoCloseable radiusGauge;

    private final Object memoryLock = new Object();
    private volatile HeapPressureMonitor heapMonitor;
    private volatile int initialMaxViewRadius = -1;
    private volatile int appliedMaxViewRadius = -1;
    private long viewRadiusRevision = -1;
    private long lastDecreaseNanos;
    private final AtomicLong lastPressureOrRecoveryNanos = new AtomicLong();
    private volatile boolean pendingSave;
    private final AtomicBoolean recoveryQueued = new AtomicBoolean();

    public PerPlayerHotRadiusService() {
        currentTargetRadius = PerPlayerHotRadiusConfig.get().getValue(PerPlayerHotRadiusConfig.MAX_RADIUS);
    }

    public void setIdlePlayerService(IdlePlayerService idlePlayerService) {
        this.idlePlayerService = idlePlayerService;
    }

    public static void restoreSavedViewRadius() {
        ViewRadiusRecovery.restore(HytaleServer.get().getConfig());
    }

    public synchronized void registerService() {
        if (registration != null) {
            return;
        }
        if (task != null) {
            task.cancel();
        }
        Object owner = new Object();
        registration = owner;
        if (PerPlayerHotRadiusConfig.get().getValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED)) {
            if (!Early.hasMixins("MixinServerViewRadius")) {
                LOGGER.atInfo().log(
                        "Memory view-radius guard runs in value-check mode because its Hyinit patch is not loaded");
            }
            try {
                initMemoryGuard();
            } catch (Exception e) {
                LOGGER.atWarning().withCause(e).log("Failed to initialize memory view-radius guard");
            }
        }

        int interval =
                Math.max(1000, PerPlayerHotRadiusConfig.get().getValue(PerPlayerHotRadiusConfig.CHECK_INTERVAL_MS));
        task = ServiceLoop.schedule(
                "Per-player hot radius",
                () -> runStep(owner),
                () -> Thread.startVirtualThread(() -> stopAfterFailure(owner)),
                5000,
                interval);
        radiusGauge = RefixesEvents.gauge("PerPlayerHotRadius target radius", this::getCurrentTargetRadius);
    }

    private synchronized void runStep(Object owner) {
        if (registration != owner) return;
        try {
            checkAndAdjust();
        } finally {
            scheduleRecovery();
        }
    }

    private synchronized void stopAfterFailure(Object owner) {
        if (registration != owner) return;
        try {
            unregisterService();
        } catch (RuntimeException | LinkageError failure) {
            LOGGER.atSevere().withCause(failure).log(
                    "Per-player hot radius could not undo its changes after it stopped");
        }
    }

    public synchronized void unregisterService() {
        registration = null;
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (radiusGauge != null) {
            try {
                radiusGauge.close();
            } catch (Exception ignored) {
            }
            radiusGauge = null;
        }
        worldTargets.clear();
        currentTargetRadius = PerPlayerHotRadiusConfig.get().getValue(PerPlayerHotRadiusConfig.MAX_RADIUS);
        restoreMemoryGuard();
        restoreHotRadii();
        if (!managedRadii.isEmpty() && !HytaleServer.get().isShuttingDown()) {
            task = ServiceLoop.schedule("Per-player hot radius restore", this::restoreHotRadii, null, 1000, 1000);
        }
    }

    private synchronized void restoreHotRadii() {
        if (registration != null) {
            return;
        }
        Set<ChunkTracker> onlineTrackers = new HashSet<>();
        for (PlayerRef playerRef : Universe.get().getPlayers()) {
            ChunkTracker tracker = playerRef.getChunkTracker();
            onlineTrackers.add(tracker);
            ManagedRadius managed;
            synchronized (tracker) {
                managed = managedRadii.get(tracker);
            }
            if (managed == null) {
                continue;
            }
            if (managed.applied == managed.original) {
                managedRadii.remove(tracker, managed);
                continue;
            }
            var reference = playerRef.getReference();
            if (reference == null || !reference.isValid()) {
                continue;
            }
            World world = reference.getStore().getExternalData().getWorld();
            if (managed.pendingRestore == reference && ++managed.missedRestores < 3) continue;
            managed.pendingRestore = reference;
            managed.missedRestores = 0;
            try {
                world.execute(ServiceLoop.guard(task, () -> {
                    synchronized (PerPlayerHotRadiusService.this) {
                        if (managed.pendingRestore != reference) {
                            return;
                        }
                        managed.pendingRestore = null;
                        if (registration != null || managedRadii.get(tracker) != managed) {
                            return;
                        }
                        if (Universe.get().getPlayer(playerRef.getUuid()) != playerRef
                                || playerRef.getReference() != reference
                                || !reference.isValid()) {
                            return;
                        }
                        IdlePlayerService idleService = idlePlayerService;
                        if (idleService != null) {
                            idleService.restoreHotRadius(
                                    playerRef, managed.original, managed.applied, managed.revision);
                        } else {
                            synchronized (tracker) {
                                if (tracker.getMaxHotLoadedRadius() == managed.applied
                                        && PlayerRadiusRevisions.hot(tracker) == managed.revision) {
                                    tracker.setMaxHotLoadedRadius(managed.original);
                                }
                            }
                        }
                        managedRadii.remove(tracker, managed);
                    }
                }));
            } catch (RuntimeException e) {
                managed.pendingRestore = null;
                LOGGER.atWarning().atMostEvery(10, TimeUnit.MINUTES).withCause(e).log(
                        "Could not queue the hot radius restore of player %s in world %s, retrying every second",
                        playerRef.getUsername(), world.getName());
            }
        }
        managedRadii.keySet().retainAll(onlineTrackers);
        if (managedRadii.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private void checkAndAdjust() {
        managedRadii.values().removeIf(managed -> Universe.get().getPlayer(managed.player.getUuid()) != managed.player);
        PerPlayerHotRadiusConfig config = PerPlayerHotRadiusConfig.get();
        Set<World> activeWorlds = new HashSet<>();

        int lowestTarget = config.getValue(PerPlayerHotRadiusConfig.MAX_RADIUS);

        for (World world : Universe.get().getWorlds().values()) {
            if (world.getPlayerRefs().isEmpty()) {
                continue;
            }
            activeWorlds.add(world);
            float worldTps = (float) TpsUtil.getWorldTps(world);
            int target = calculateTargetRadius(worldTps, (float) TpsUtil.getTargetTps(world));
            WorldTarget state = worldTargets.computeIfAbsent(world, ignored -> new WorldTarget());
            synchronized (state) {
                if (state.radius >= 0 && target > state.radius) target = state.radius + RADIUS_INCREASE_STEP;
                state.radius = target;
                state.tps = worldTps;
                lowestTarget = Math.min(lowestTarget, target);
                if (state.queued) continue;
                state.queued = true;
            }
            try {
                world.execute(ServiceLoop.guard(task, () -> applyToWorld(world, state)));
            } catch (RuntimeException e) {
                synchronized (state) {
                    state.queued = false;
                }
                LOGGER.atWarning().atMostEvery(10, TimeUnit.MINUTES).withCause(e).log(
                        "Could not queue hot radius adjustment in world %s", world.getName());
            }
        }
        worldTargets.keySet().retainAll(activeWorlds);
        currentTargetRadius = lowestTarget;
    }

    public int getCurrentTargetRadius() {
        return currentTargetRadius;
    }

    private static int calculateTargetRadius(float tps, float targetTps) {
        PerPlayerHotRadiusConfig config = PerPlayerHotRadiusConfig.get();
        int minRadius = config.getValue(PerPlayerHotRadiusConfig.MIN_RADIUS);
        int maxRadius = config.getValue(PerPlayerHotRadiusConfig.MAX_RADIUS);
        float tpsLow = (float) (config.getValue(PerPlayerHotRadiusConfig.TPS_LOW_FRACTION) * targetTps);
        float tpsHigh = (float) (config.getValue(PerPlayerHotRadiusConfig.TPS_HIGH_FRACTION) * targetTps);

        if (tps <= tpsLow) {
            return minRadius;
        } else if (tps >= tpsHigh) {
            return maxRadius;
        } else {
            float ratio = (tps - tpsLow) / (tpsHigh - tpsLow);
            int range = maxRadius - minRadius;
            return minRadius + (int) (range * ratio);
        }
    }

    private static final class WorldTarget {
        int radius = -1;
        float tps;
        boolean queued;
    }

    private void applyToWorld(World world, WorldTarget state) {
        int target;
        float tps;
        synchronized (state) {
            state.queued = false;
            target = state.radius;
            tps = state.tps;
        }
        IdlePlayerService idle = idlePlayerService;
        int changed = 0;
        for (PlayerRef player : world.getPlayerRefs()) {
            var reference = player.getReference();
            if (reference == null
                    || !reference.isValid()
                    || reference.getStore().getExternalData().getWorld() != world
                    || Universe.get().getPlayer(player.getUuid()) != player) continue;
            ChunkTracker tracker = player.getChunkTracker();
            synchronized (tracker) {
                if (worldTargets.get(world) != state) break;
                if (idle != null && idle.isIdle(player)) continue;
                if (updateHotRadius(player, tracker, target)) changed++;
            }
        }
        if (changed == 0) return;
        CHANGED.add(changed);
        String message = String.format(
                java.util.Locale.ROOT,
                "Hot radius target %d in world %s (TPS %.1f, players changed %d)",
                target,
                world.getName(),
                tps,
                changed);
        LOGGER.atInfo().log("%s", message);
        RefixesEvents.action("PerPlayerHotRadius", message);
    }

    private boolean updateHotRadius(PlayerRef player, ChunkTracker tracker, int radius) {
        int currentRadius = tracker.getMaxHotLoadedRadius();
        long revision = PlayerRadiusRevisions.hot(tracker);
        ManagedRadius managed = managedRadii.get(tracker);
        if (managed == null) {
            managed = new ManagedRadius(
                    player, currentRadius, currentRadius != ChunkTracker.MAX_HOT_LOADED_RADIUS, revision);
            managedRadii.put(tracker, managed);
        } else if (currentRadius != managed.applied || revision != managed.revision) {
            managed.original = currentRadius;
            managed.capped = true;
        }
        int desired = managed.capped ? Math.min(radius, managed.original) : radius;
        if (currentRadius == desired) {
            managed.applied = currentRadius;
            managed.revision = revision;
            return false;
        }
        tracker.setMaxHotLoadedRadius(desired);
        managed.applied = tracker.getMaxHotLoadedRadius();
        managed.revision = PlayerRadiusRevisions.hot(tracker);
        return managed.applied != currentRadius;
    }

    private static final class ManagedRadius {
        final PlayerRef player;
        int original;
        int applied;
        boolean capped;
        long revision;
        Ref<EntityStore> pendingRestore;
        int missedRestores;

        ManagedRadius(PlayerRef player, int original, boolean capped, long revision) {
            this.player = player;
            this.original = original;
            this.applied = original;
            this.capped = capped;
            this.revision = revision;
        }
    }

    private void initMemoryGuard() {
        synchronized (memoryLock) {
            HytaleServerConfig config = HytaleServer.get().getConfig();
            synchronized (config) {
                initialMaxViewRadius = appliedMaxViewRadius = config.getMaxViewRadius();
                viewRadiusRevision = memoryViewRadiusRevision(config);
            }
            lastDecreaseNanos = System.nanoTime();
            HeapPressureMonitor monitor = new HeapPressureMonitor();
            heapMonitor = monitor;
            double threshold = PerPlayerHotRadiusConfig.get().getValue(PerPlayerHotRadiusConfig.MEMORY_HEAP_THRESHOLD);
            AtomicBoolean pending = new AtomicBoolean();
            monitor.start(threshold, () -> {
                if (heapMonitor != monitor) return;
                lastPressureOrRecoveryNanos.set(System.nanoTime());
                if (pending.compareAndSet(false, true)) {
                    Thread.startVirtualThread(() -> {
                        try {
                            synchronized (memoryLock) {
                                if (heapMonitor == monitor) onMemoryPressure();
                            }
                        } finally {
                            pending.set(false);
                        }
                    });
                }
            });
        }
    }

    private void restoreMemoryGuard() {
        synchronized (memoryLock) {
            if (heapMonitor == null) return;
            heapMonitor.stop();
            heapMonitor = null;
            HytaleServerConfig config = HytaleServer.get().getConfig();
            boolean changed = currentMemoryViewRadius(config) != initialMaxViewRadius
                    && setMemoryViewRadius(config, initialMaxViewRadius);
            finishPendingSave(config);
            pendingSave = false;
            if (changed) EntityViewRadius.syncAll();
        }
    }

    private void onMemoryPressure() {
        synchronized (memoryLock) {
            if (heapMonitor == null) return;
            long now = System.nanoTime();
            lastPressureOrRecoveryNanos.set(now);
            HytaleServerConfig serverConfig = HytaleServer.get().getConfig();
            if (!finishPendingSave(serverConfig)) return;
            PerPlayerHotRadiusConfig config = PerPlayerHotRadiusConfig.get();
            int current = currentMemoryViewRadius(serverConfig);
            long interval = Math.max(1000L, config.getValue(PerPlayerHotRadiusConfig.CHECK_INTERVAL_MS));
            if (now - lastDecreaseNanos < TimeUnit.MILLISECONDS.toNanos(interval)) return;
            int minView = Math.max(1, config.getValue(PerPlayerHotRadiusConfig.MEMORY_MIN_VIEW_RADIUS));
            double factor = config.getValue(PerPlayerHotRadiusConfig.MEMORY_VIEW_DECREASE_FACTOR);
            int target = Math.max(minView, (int) Math.floor(factor * current));
            if (target >= current || !setMemoryViewRadius(serverConfig, target)) return;
            lastDecreaseNanos = now;
            finishAdjustment(serverConfig);
            LOGGER.atWarning().log("Memory pressure: reducing max view radius %d -> %d", current, target);
            RefixesEvents.action("PerPlayerHotRadius", "memory view radius " + current + " to " + target);
        }
    }

    private void scheduleRecovery() {
        HeapPressureMonitor monitor = heapMonitor;
        if (monitor == null
                || (!pendingSave && appliedMaxViewRadius == initialMaxViewRadius)
                || !PerPlayerHotRadiusConfig.get().getValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED)
                || !recoveryQueued.compareAndSet(false, true)) return;
        ServiceLoop loop = task;
        Thread.startVirtualThread(() -> {
            try {
                loop.guard(() -> {
                            synchronized (memoryLock) {
                                if (monitor == heapMonitor) recoverViewRadius();
                            }
                        })
                        .run();
            } finally {
                recoveryQueued.set(false);
            }
        });
    }

    private void recoverViewRadius() {
        synchronized (memoryLock) {
            if (heapMonitor == null) return;
            HytaleServerConfig serverConfig = HytaleServer.get().getConfig();
            if (!finishPendingSave(serverConfig)) return;
            PerPlayerHotRadiusConfig config = PerPlayerHotRadiusConfig.get();
            int current = currentMemoryViewRadius(serverConfig);
            if (current >= initialMaxViewRadius) return;
            long now = System.nanoTime();
            if (heapMonitor.currentAfterGcRatio() >= config.getValue(PerPlayerHotRadiusConfig.MEMORY_HEAP_THRESHOLD)) {
                lastPressureOrRecoveryNanos.set(now);
                return;
            }
            long wait = Math.max(1, config.getValue(PerPlayerHotRadiusConfig.MEMORY_RECOVERY_WAIT_SECONDS));
            if (now - lastPressureOrRecoveryNanos.get() < TimeUnit.SECONDS.toNanos(wait)) return;
            int target = Math.min(current + MEMORY_VIEW_INCREASE_STEP, initialMaxViewRadius);
            if (!setMemoryViewRadius(serverConfig, target)) return;
            lastPressureOrRecoveryNanos.set(now);
            finishAdjustment(serverConfig);
            LOGGER.atInfo().log("Memory recovered: increasing max view radius %d -> %d", current, target);
        }
    }

    private int currentMemoryViewRadius(HytaleServerConfig config) {
        boolean hadMarker = appliedMaxViewRadius != initialMaxViewRadius || pendingSave;
        synchronized (config) {
            if (stillOwnsViewRadius(config)) return appliedMaxViewRadius;
        }
        if (hadMarker) ViewRadiusRecovery.discard();
        return appliedMaxViewRadius;
    }

    private boolean stillOwnsViewRadius(HytaleServerConfig config) {
        int current = config.getMaxViewRadius();
        long revision = memoryViewRadiusRevision(config);
        if (current == appliedMaxViewRadius && revision == viewRadiusRevision) return true;
        initialMaxViewRadius = appliedMaxViewRadius = current;
        viewRadiusRevision = revision;
        pendingSave = false;
        return false;
    }

    private boolean setMemoryViewRadius(HytaleServerConfig config, int radius) {
        if (radius != initialMaxViewRadius
                && !ViewRadiusRecovery.prepare(initialMaxViewRadius, appliedMaxViewRadius, radius)) return false;
        synchronized (config) {
            if (stillOwnsViewRadius(config)) {
                config.setMaxViewRadius(radius);
                appliedMaxViewRadius = config.getMaxViewRadius();
                viewRadiusRevision = memoryViewRadiusRevision(config);
                pendingSave = true;
                return true;
            }
        }
        ViewRadiusRecovery.discard();
        return false;
    }

    private void finishAdjustment(HytaleServerConfig config) {
        EntityViewRadius.syncAll();
        finishPendingSave(config);
    }

    private boolean finishPendingSave(HytaleServerConfig config) {
        if (!pendingSave) return true;
        pendingSave = !ViewRadiusRecovery.settle(config, initialMaxViewRadius, appliedMaxViewRadius);
        currentMemoryViewRadius(config);
        return !pendingSave;
    }

    static long memoryViewRadiusRevision(HytaleServerConfig config) {
        return Early.isEnabled() ? RadiusWrites.revision(config) : -1;
    }

    private static final class RadiusWrites {
        private static long revision(HytaleServerConfig config) {
            return config instanceof ServerViewRadiusAccess access ? access.refixes$getViewRadiusRevision() : -1;
        }
    }
}
