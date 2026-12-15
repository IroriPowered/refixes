package cc.irori.refixes.service;

import cc.irori.refixes.config.impl.IdlePlayerHandlerConfig;
import cc.irori.refixes.jfr.RefixesEvents;
import cc.irori.refixes.util.EntityViewRadius;
import cc.irori.refixes.util.Logs;
import cc.irori.refixes.util.PlayerRadiusRevisions;
import cc.irori.refixes.util.ServiceLoop;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import org.joml.Vector3d;

/**
 * Detects AFK players and reduces their view/hot/minLoaded
 * radius to save chunk loading resources. Restores settings when they move.
 */
public class IdlePlayerService {
    private static final HytaleLogger LOGGER = Logs.logger();
    private static final LongAdder APPLIED = RefixesEvents.counter("IdlePlayer applied");
    private static final LongAdder RESTORED = RefixesEvents.counter("IdlePlayer restored");

    private static final float LOOK_THRESHOLD_RADIANS = 0.05f;

    private final Map<UUID, PlayerIdleState> playerStates = new ConcurrentHashMap<>();
    private ServiceLoop task;
    private boolean registered;
    private AutoCloseable idleGauge;

    public synchronized void registerService() {
        if (registered) {
            return;
        }
        if (task != null) task.cancel();
        registered = true;
        int intervalSec =
                Math.max(5, IdlePlayerHandlerConfig.get().getValue(IdlePlayerHandlerConfig.CHECK_INTERVAL_SECONDS));
        task = ServiceLoop.schedule(
                "Idle player handler", this::evaluatePlayers, this::unregisterService, 5000, intervalSec * 1000L);
        idleGauge = RefixesEvents.gauge("IdlePlayer idle", () -> getIdleCount());
        if (IdlePlayerHandlerConfig.get().getValue(IdlePlayerHandlerConfig.REDUCE_MIN_LOADED_RADIUS)) {
            LOGGER.atInfo().log(
                    "AFK minimum-loaded radius affects legacy columns only; independent sections use view/hot radii");
        }
    }

    public synchronized void unregisterService() {
        registered = false;
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (idleGauge != null) {
            try {
                idleGauge.close();
            } catch (Exception ignored) {
            }
            idleGauge = null;
        }
        restoreOnStop();
        if (!playerStates.isEmpty() && !HytaleServer.get().isShuttingDown()) {
            task = ServiceLoop.schedule("Idle player restore", this::restoreOnStop, null, 1000, 1000);
        }
    }

    private synchronized void restoreOnStop() {
        if (registered) return;
        for (PlayerIdleState state : playerStates.values()) {
            PlayerRef player = state.player;
            state.pendingApply = false;
            if (!state.wasIdle || Universe.get().getPlayer(player.getUuid()) != player) {
                playerStates.remove(player.getUuid(), state);
            } else {
                restorePlayerSettings(player, state);
            }
        }
        if (playerStates.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private synchronized void evaluatePlayers() {
        IdlePlayerHandlerConfig cfg = IdlePlayerHandlerConfig.get();
        if (!registered || !cfg.getValue(IdlePlayerHandlerConfig.ENABLED)) {
            return;
        }

        long now = System.currentTimeMillis();
        long timeoutMs = Math.max(30, cfg.getValue(IdlePlayerHandlerConfig.IDLE_TIMEOUT_SECONDS)) * 1000L;
        double movementThreshold = cfg.getValue(IdlePlayerHandlerConfig.MOVEMENT_THRESHOLD);

        for (PlayerRef playerRef : Universe.get().getPlayers()) {
            if (playerRef == null) {
                continue;
            }
            UUID uuid = playerRef.getUuid();
            PlayerIdleState state = playerStates.get(uuid);
            if (state == null || state.player != playerRef) {
                state = new PlayerIdleState(playerRef);
                playerStates.put(uuid, state);
            }

            Vector3d currentPos = playerRef.getTransform().getPosition();
            Rotation3f head = playerRef.getHeadRotation();

            Ref<EntityStore> reference = playerRef.getReference();
            if (reference != state.reference || state.moved(currentPos, head, movementThreshold)) {
                state.reference = reference;
                state.markActivity();
            }
            if (state.needsRestore) restorePlayerSettings(playerRef, state);
            if (state.lastPosition == null) {
                state.lastPosition = new Vector3d(currentPos);
            } else {
                state.lastPosition.set(currentPos);
            }
            state.lastPitch = head.x;
            state.lastYaw = head.y;
            state.hasLook = true;

            if (!state.wasIdle && now - state.lastActivityMs > timeoutMs) {
                applyIdleSettings(playerRef, state, cfg);
            }
        }

        // Clean up disconnected players
        playerStates.values().removeIf(state -> Universe.get().getPlayer(state.player.getUuid()) != state.player);
    }

    public int getIdleCount() {
        int idle = 0;
        for (PlayerIdleState state : playerStates.values()) {
            if (state.wasIdle && Universe.get().getPlayer(state.player.getUuid()) == state.player) {
                idle++;
            }
        }
        return idle;
    }

    public boolean isIdle(UUID uuid) {
        PlayerRef player = Universe.get().getPlayer(uuid);
        return player != null && isIdle(player);
    }

    boolean isIdle(PlayerRef player) {
        PlayerIdleState state = playerStates.get(player.getUuid());
        return state != null && state.player == player && (state.wasIdle || state.pendingApply);
    }

    private void applyIdleSettings(PlayerRef playerRef, PlayerIdleState state, IdlePlayerHandlerConfig cfg) {
        Ref<EntityStore> reference = state.reference;
        if (reference == null || !reference.isValid()) return;
        World world = reference.getStore().getExternalData().getWorld();
        if (state.pendingApply && ++state.missedApplies < 2) return;
        state.pendingApply = true;
        state.missedApplies = 0;
        long activity = state.activity;

        try {
            world.execute(ServiceLoop.guard(task, () -> {
                synchronized (IdlePlayerService.this) {
                    if (!state.pendingApply || state.activity != activity) return;
                    state.pendingApply = false;
                    if (!registered || !cfg.getValue(IdlePlayerHandlerConfig.ENABLED) || !isCurrent(state, reference))
                        return;
                    if (state.moved(
                            playerRef.getTransform().getPosition(),
                            playerRef.getHeadRotation(),
                            cfg.getValue(IdlePlayerHandlerConfig.MOVEMENT_THRESHOLD))) {
                        state.markActivity();
                        return;
                    }
                    try {
                        ChunkTracker tracker = playerRef.getChunkTracker();
                        synchronized (tracker) {
                            int currentMinLoaded = tracker.getMinLoadedRadius();

                            if (cfg.getValue(IdlePlayerHandlerConfig.REDUCE_VIEW_RADIUS)) {
                                Player player = reference.getStore().getComponent(reference, Player.getComponentType());
                                if (player != null) {
                                    int currentView = player.getClientViewRadius();
                                    int idleView = Math.max(2, cfg.getValue(IdlePlayerHandlerConfig.IDLE_VIEW_RADIUS));
                                    if (currentView > idleView) {
                                        if (state.savedViewRadius == null) {
                                            state.savedViewRadius = currentView;
                                        }
                                        player.setClientViewRadius(idleView);
                                        state.appliedViewRadius = player.getClientViewRadius();
                                        state.appliedViewRevision = PlayerRadiusRevisions.view(tracker);
                                        if (tracker.getMinLoadedRadius() != currentMinLoaded) {
                                            if (state.savedMinLoadedRadius == null) {
                                                state.savedMinLoadedRadius = currentMinLoaded;
                                            }
                                            state.appliedMinLoadedRadius = tracker.getMinLoadedRadius();
                                            state.appliedMinRevision = PlayerRadiusRevisions.min(tracker);
                                        }
                                        EntityViewRadius.sync(playerRef, player);
                                    }
                                }
                            }

                            if (cfg.getValue(IdlePlayerHandlerConfig.REDUCE_HOT_RADIUS)) {
                                int currentHot = tracker.getMaxHotLoadedRadius();
                                int idleHot = Math.max(2, cfg.getValue(IdlePlayerHandlerConfig.IDLE_HOT_RADIUS));
                                if (currentHot > idleHot) {
                                    if (state.savedHotRadius == null) {
                                        state.savedHotRadius = currentHot;
                                        state.savedHotRevision = PlayerRadiusRevisions.hot(tracker);
                                    }
                                    tracker.setMaxHotLoadedRadius(idleHot);
                                    state.appliedHotRadius = tracker.getMaxHotLoadedRadius();
                                    state.appliedHotRevision = PlayerRadiusRevisions.hot(tracker);
                                }
                            }

                            if (cfg.getValue(IdlePlayerHandlerConfig.REDUCE_MIN_LOADED_RADIUS)) {
                                int idleMinLoaded =
                                        Math.max(2, cfg.getValue(IdlePlayerHandlerConfig.IDLE_MIN_LOADED_RADIUS));
                                if (currentMinLoaded > idleMinLoaded) {
                                    if (state.savedMinLoadedRadius == null) {
                                        state.savedMinLoadedRadius = currentMinLoaded;
                                    }
                                    tracker.setMinLoadedRadius(idleMinLoaded);
                                    state.appliedMinLoadedRadius = tracker.getMinLoadedRadius();
                                    state.appliedMinRevision = PlayerRadiusRevisions.min(tracker);
                                }
                            }
                            state.wasIdle = true;
                        }

                        LOGGER.atInfo().log("Applied idle settings for player %s", playerRef.getUuid());
                        APPLIED.increment();
                    } catch (RuntimeException t) {
                        LOGGER.atWarning().withCause(t).log(
                                "Failed to apply idle settings for player %s", playerRef.getUuid());
                        if (state.savedViewRadius != null
                                || state.savedHotRadius != null
                                || state.savedMinLoadedRadius != null) {
                            state.wasIdle = true;
                            state.needsRestore = true;
                        }
                    }
                }
            }));
        } catch (RuntimeException e) {
            state.pendingApply = false;
            LOGGER.atWarning().withCause(e).log("Failed to queue idle settings for player %s", playerRef.getUuid());
        }
    }

    private void restorePlayerSettings(PlayerRef playerRef, PlayerIdleState state) {
        state.needsRestore = true;
        Ref<EntityStore> reference = playerRef.getReference();
        if (reference == null || !reference.isValid()) return;
        if (state.pendingRestore == reference && ++state.missedRestores < 2) return;
        state.pendingRestore = reference;
        state.missedRestores = 0;
        World world = reference.getStore().getExternalData().getWorld();

        try {
            world.execute(ServiceLoop.guard(task, () -> {
                synchronized (IdlePlayerService.this) {
                    if (state.pendingRestore != reference) return;
                    state.pendingRestore = null;
                    if (!state.needsRestore || !isCurrent(state, reference)) return;
                    try {
                        ChunkTracker tracker = playerRef.getChunkTracker();
                        synchronized (tracker) {
                            if (state.savedViewRadius != null) {
                                Player player = reference.getStore().getComponent(reference, Player.getComponentType());
                                if (player == null) {
                                    return;
                                }
                                if (Objects.equals(state.appliedViewRadius, player.getClientViewRadius())
                                        && state.appliedViewRevision == PlayerRadiusRevisions.view(tracker)) {
                                    PlayerRadiusRevisions.restoreView(player, state.savedViewRadius);
                                    EntityViewRadius.sync(playerRef, player);
                                }
                                state.savedViewRadius = null;
                                state.appliedViewRadius = null;
                            }

                            if (state.savedHotRadius != null) {
                                if (Objects.equals(state.appliedHotRadius, tracker.getMaxHotLoadedRadius())
                                        && state.appliedHotRevision == PlayerRadiusRevisions.hot(tracker)) {
                                    PlayerRadiusRevisions.restoreHot(
                                            tracker, state.savedHotRadius, state.savedHotRevision);
                                }
                                state.savedHotRadius = null;
                                state.appliedHotRadius = null;
                            }

                            if (state.savedMinLoadedRadius != null
                                    && Objects.equals(state.appliedMinLoadedRadius, tracker.getMinLoadedRadius())
                                    && state.appliedMinRevision == PlayerRadiusRevisions.min(tracker)) {
                                tracker.setMinLoadedRadius(state.savedMinLoadedRadius);
                            }
                            state.savedMinLoadedRadius = null;
                            state.appliedMinLoadedRadius = null;
                        }

                        state.wasIdle = false;
                        state.needsRestore = false;
                        if (!registered) {
                            playerStates.remove(playerRef.getUuid(), state);
                        }
                        LOGGER.atInfo().log("Restored settings for player %s", playerRef.getUuid());
                        RESTORED.increment();
                    } catch (RuntimeException t) {
                        LOGGER.atWarning().withCause(t).log(
                                "Failed to restore settings for player %s", playerRef.getUuid());
                    }
                }
            }));
        } catch (RuntimeException e) {
            state.pendingRestore = null;
            LOGGER.atWarning().withCause(e).log(
                    "Failed to queue radius restoration for player %s", playerRef.getUuid());
        }
    }

    private boolean isCurrent(PlayerIdleState state, Ref<EntityStore> reference) {
        PlayerRef player = state.player;
        return playerStates.get(player.getUuid()) == state
                && Universe.get().getPlayer(player.getUuid()) == player
                && player.getReference() == reference
                && reference.isValid();
    }

    synchronized void restoreHotRadius(PlayerRef playerRef, int radius, int appliedRadius, long appliedRevision) {
        PlayerIdleState state = playerStates.get(playerRef.getUuid());
        if (state != null && state.player != playerRef) state = null;
        ChunkTracker tracker = playerRef.getChunkTracker();
        synchronized (tracker) {
            int currentRadius = tracker.getMaxHotLoadedRadius();
            long revision = PlayerRadiusRevisions.hot(tracker);
            if (state != null && state.savedHotRadius != null) {
                if (Objects.equals(state.appliedHotRadius, currentRadius)
                        && state.appliedHotRevision == revision
                        && Objects.equals(state.savedHotRadius, appliedRadius)
                        && state.savedHotRevision == appliedRevision) {
                    state.savedHotRadius = radius;
                }
                return;
            }
            if (currentRadius != appliedRadius || revision != appliedRevision) {
                return;
            }
            if (state != null
                    && state.wasIdle
                    && IdlePlayerHandlerConfig.get().getValue(IdlePlayerHandlerConfig.REDUCE_HOT_RADIUS)) {
                state.savedHotRadius = radius;
                state.savedHotRevision = appliedRevision;
                state.appliedHotRadius = currentRadius;
                state.appliedHotRevision = revision;
            } else {
                tracker.setMaxHotLoadedRadius(radius);
            }
        }
    }

    private static boolean hasPlayerMoved(Vector3d prev, Vector3d curr, double threshold) {
        double dx = prev.x() - curr.x();
        double dz = prev.z() - curr.z();
        // Only check XZ movement; ignore Y to avoid false positives from falling
        return dx * dx + dz * dz > threshold * threshold;
    }

    private static boolean hasPlayerLooked(PlayerIdleState state, Rotation3f head) {
        return Math.abs(head.x - state.lastPitch) > LOOK_THRESHOLD_RADIANS
                || Math.abs(head.y - state.lastYaw) > LOOK_THRESHOLD_RADIANS;
    }

    private static final class PlayerIdleState {
        final PlayerRef player;
        Ref<EntityStore> reference;
        long lastActivityMs = System.currentTimeMillis();
        long activity;
        Vector3d lastPosition;
        float lastPitch;
        float lastYaw;
        boolean hasLook;
        volatile boolean wasIdle;
        Integer savedViewRadius;
        Integer savedHotRadius;
        Integer savedMinLoadedRadius;
        Integer appliedViewRadius;
        Integer appliedHotRadius;
        Integer appliedMinLoadedRadius;
        long savedHotRevision = -1;
        long appliedViewRevision = -1;
        long appliedHotRevision = -1;
        long appliedMinRevision = -1;
        volatile boolean pendingApply;
        boolean needsRestore;
        Ref<EntityStore> pendingRestore;
        int missedApplies;
        int missedRestores;

        PlayerIdleState(PlayerRef player) {
            this.player = player;
            reference = player.getReference();
        }

        boolean moved(Vector3d position, Rotation3f head, double threshold) {
            return (lastPosition != null && hasPlayerMoved(lastPosition, position, threshold))
                    || (hasLook && hasPlayerLooked(this, head));
        }

        void markActivity() {
            this.lastActivityMs = System.currentTimeMillis();
            activity++;
            pendingApply = false;
            if (wasIdle) needsRestore = true;
        }
    }
}
