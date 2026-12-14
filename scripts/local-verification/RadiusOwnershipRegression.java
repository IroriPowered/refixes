package cc.irori.refixes.service;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.config.impl.IdlePlayerHandlerConfig;
import cc.irori.refixes.config.impl.IdleWorldPauseConfig;
import cc.irori.refixes.config.impl.PerPlayerHotRadiusConfig;
import cc.irori.refixes.util.ServiceLoop;
import cc.irori.refixes.util.TpsUtil;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.HytaleServerConfig;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Ownership of player radii, the server max view radius and world pauses, with the Refixes ownership Mixins
 * ("mixins", stubs that record write revisions like the early Mixins) and without them ("plain", value checks).
 */
public final class RadiusOwnershipRegression {
    private static final Path RESTORE = Path.of("mods", "IroriPowered_Refixes", "viewradius-restore");
    private static boolean mixins;

    public static void main(String[] args) throws Exception {
        mixins = args.length > 0 && args[0].equals("mixins");
        if (mixins) {
            System.setProperty(
                    "cc.irori.refixes.early.enabledMixins",
                    "MixinChunkTrackerRadiusWrites\nMixinPlayerRadiusWrites\nMixinServerViewRadius\nMixinWorldPauseOwner");
        }
        IdlePlayerHandlerConfig idle = IdlePlayerHandlerConfig.get();
        idle.setValue(IdlePlayerHandlerConfig.ENABLED, true);
        idle.setValue(IdlePlayerHandlerConfig.IDLE_VIEW_RADIUS, 4);
        idle.setValue(IdlePlayerHandlerConfig.IDLE_HOT_RADIUS, 3);
        idle.setValue(IdlePlayerHandlerConfig.IDLE_MIN_LOADED_RADIUS, 2);
        PerPlayerHotRadiusConfig.get().setValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED, false);

        idleCycleRestores();
        idleKeepsForeignWrites();
        idleSameValueForeignWrite();
        hotRadiusShrinksAndRestores();
        hotRadiusForeignWriteBecomesCeiling();
        hotRadiusForeignWriteKeptOnStop();
        memoryGuardRestores();
        memoryGuardKeepsForeignWrite();
        worldPauseCycle();
        worldPauseForeignUnpause();
        worldPauseStopUndoesOnlyOwn();
        System.out.println("RadiusOwnershipRegression passed (" + (mixins ? "with" : "without") + " ownership Mixins)");
    }

    // ---- Idle player handler

    private static void idleCycleRestores() throws Exception {
        Fixture f = new Fixture("idle-cycle");
        IdlePlayerService service = idleService();
        f.idle(service);
        require(f.player.getClientViewRadius() == 4, "idle view radius not applied: " + f.player.getClientViewRadius());
        require(f.tracker.getMaxHotLoadedRadius() == 3, "idle hot radius not applied");
        require(f.tracker.getMinLoadedRadius() == 2, "idle minimum loaded radius not applied");
        f.wake(service);
        require(f.player.getClientViewRadius() == 12, "view radius not restored: " + f.player.getClientViewRadius());
        require(f.tracker.getMaxHotLoadedRadius() == 8, "hot radius not restored");
        require(f.tracker.getMinLoadedRadius() == 6, "minimum loaded radius not restored");
        service.unregisterService();
        f.close();
    }

    private static void idleKeepsForeignWrites() throws Exception {
        Fixture f = new Fixture("idle-foreign");
        IdlePlayerService service = idleService();
        f.idle(service);
        f.player.setClientViewRadius(10); // /viewradius or the client view-distance packet
        f.tracker.setMaxHotLoadedRadius(5); // another plugin
        f.wake(service);
        require(f.player.getClientViewRadius() == 10, "foreign view radius overwritten: " + f.player.getClientViewRadius());
        require(f.tracker.getMaxHotLoadedRadius() == 5, "foreign hot radius overwritten: " + f.tracker.getMaxHotLoadedRadius());
        require(f.tracker.getMinLoadedRadius() == 6, "untouched minimum loaded radius not restored");
        service.unregisterService();
        f.close();
    }

    private static void idleSameValueForeignWrite() throws Exception {
        Fixture f = new Fixture("idle-same-value");
        IdlePlayerService service = idleService();
        f.idle(service);
        f.player.setClientViewRadius(4); // the value Refixes wrote
        f.wake(service);
        int expected = mixins ? 4 : 12;
        require(
                f.player.getClientViewRadius() == expected,
                "same-value foreign write: expected " + expected + ", got " + f.player.getClientViewRadius());
        service.unregisterService();
        f.close();
    }

    private static IdlePlayerService idleService() throws Exception {
        IdlePlayerService service = new IdlePlayerService();
        service.registerService();
        ((ServiceLoop) get(service, "task")).cancel();
        return service;
    }

    // ---- Per-player hot radius

    private static void hotRadiusShrinksAndRestores() throws Exception {
        Fixture f = new Fixture("hot-cycle");
        PerPlayerHotRadiusService service = hotService();
        TpsUtil.tps = 10;
        adjust(service, f);
        require(f.tracker.getMaxHotLoadedRadius() == 2, "low TPS did not shrink: " + f.tracker.getMaxHotLoadedRadius());
        stopHot(service, f);
        require(f.tracker.getMaxHotLoadedRadius() == 8, "stop did not restore: " + f.tracker.getMaxHotLoadedRadius());
        f.close();
    }

    private static void hotRadiusForeignWriteBecomesCeiling() throws Exception {
        Fixture f = new Fixture("hot-ceiling");
        PerPlayerHotRadiusService service = hotService();
        TpsUtil.tps = 10;
        adjust(service, f);
        require(f.tracker.getMaxHotLoadedRadius() == 2, "low TPS did not shrink");
        f.tracker.setMaxHotLoadedRadius(5);
        adjust(service, f);
        require(f.tracker.getMaxHotLoadedRadius() == 2, "shrink did not stay below the foreign ceiling");
        TpsUtil.tps = 30;
        for (int i = 0; i < 10; i++) adjust(service, f);
        require(
                f.tracker.getMaxHotLoadedRadius() == 5,
                "recovery passed the foreign ceiling: " + f.tracker.getMaxHotLoadedRadius());
        stopHot(service, f);
        require(f.tracker.getMaxHotLoadedRadius() == 5, "stop overwrote the foreign ceiling");
        f.close();
    }

    private static void hotRadiusForeignWriteKeptOnStop() throws Exception {
        Fixture f = new Fixture("hot-stop-foreign");
        PerPlayerHotRadiusService service = hotService();
        TpsUtil.tps = 10;
        adjust(service, f);
        f.tracker.setMaxHotLoadedRadius(6);
        stopHot(service, f);
        require(f.tracker.getMaxHotLoadedRadius() == 6, "stop restored over a foreign write: " + f.tracker.getMaxHotLoadedRadius());
        f.close();
    }

    private static PerPlayerHotRadiusService hotService() throws Exception {
        PerPlayerHotRadiusService service = new PerPlayerHotRadiusService();
        service.registerService();
        ((ServiceLoop) get(service, "task")).cancel();
        return service;
    }

    private static void adjust(PerPlayerHotRadiusService service, Fixture f) throws Exception {
        call(service, "checkAndAdjust");
        f.world.drain();
    }

    private static void stopHot(PerPlayerHotRadiusService service, Fixture f) throws Exception {
        service.unregisterService();
        f.world.drain();
        ServiceLoop restore = (ServiceLoop) get(service, "task");
        if (restore != null) restore.cancel();
    }

    // ---- Memory guard

    private static void memoryGuardRestores() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        require("12".equals(Files.readString(RESTORE)), "baseline not saved");
        pressure(service);
        require(config().getMaxViewRadius() == 9, "pressure did not lower: " + config().getMaxViewRadius());
        require("12".equals(Files.readString(RESTORE)), "baseline lost under pressure");
        service.unregisterService();
        require(config().getMaxViewRadius() == 12, "stop did not restore: " + config().getMaxViewRadius());
        require(!Files.exists(RESTORE), "restore file left after a clean stop");
    }

    private static void memoryGuardKeepsForeignWrite() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        pressure(service);
        config().setMaxViewRadius(10); // /maxviewradius
        set(service, "lastViewAdjustmentMs", 0L);
        call(service, "recoverViewRadius");
        require(config().getMaxViewRadius() == 10, "foreign max view radius overwritten: " + config().getMaxViewRadius());
        require("10".equals(Files.readString(RESTORE)), "foreign value is not the new baseline");
        pressure(service);
        require(config().getMaxViewRadius() == 7, "pressure ignored the new baseline: " + config().getMaxViewRadius());
        service.unregisterService();
        require(config().getMaxViewRadius() == 10, "stop did not restore the foreign baseline");
        require(!Files.exists(RESTORE), "restore file left after a clean stop");
    }

    private static PerPlayerHotRadiusService memoryService(int radius) throws Exception {
        HytaleServer.get().config = new HytaleServerConfig();
        config().setMaxViewRadius(radius);
        PerPlayerHotRadiusConfig.get().setValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED, true);
        try {
            return hotService();
        } finally {
            PerPlayerHotRadiusConfig.get().setValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED, false);
        }
    }

    private static void pressure(PerPlayerHotRadiusService service) throws Exception {
        set(service, "lastViewAdjustmentMs", 0L);
        call(service, "onMemoryPressure");
    }

    private static HytaleServerConfig config() {
        return HytaleServer.get().getConfig();
    }

    // ---- Idle world pause

    private static void worldPauseCycle() throws Exception {
        World world = addWorld("pause-cycle");
        ChunkLoaderService loaders = new ChunkLoaderService();
        IdleWorldPauseService service = pauseService(loaders);
        pauseCheck(service, world);
        require(world.isPaused(), "empty world not paused");
        // Hytale unpauses a world when a player joins it (World.addPlayer).
        world.players.add(new PlayerRef(new ChunkTracker()));
        world.setPaused(false);
        pauseCheck(service, world);
        require(!world.isPaused(), "world with a player paused again");
        world.players.clear();
        pauseCheck(service, world);
        require(world.isPaused(), "world empty again not paused");
        loaders.kept.add(world.getName());
        pauseCheck(service, world);
        require(!world.isPaused(), "chunk loader did not resume the world");
        service.unregisterService();
        Universe.get().getWorlds().remove(world.getName());
    }

    private static void worldPauseForeignUnpause() throws Exception {
        World world = addWorld("pause-foreign");
        IdleWorldPauseService service = pauseService(null);
        pauseCheck(service, world);
        require(world.isPaused(), "empty world not paused");
        world.setPaused(false); // another plugin
        world.drain();
        require(!world.isPaused(), "foreign unpause undone without a check");
        pauseCheck(service, world);
        require(world.isPaused(), "idle world not paused again by the normal rule");
        world.setPaused(false); // another plugin unpauses, a check runs, then it pauses the world itself
        pauseCheck(service, world);
        world.setPaused(true);
        stopPause(service, world);
        if (!mixins) {
            // The check re-paused the world and claimed it again, so the foreign pause is indistinguishable.
            require(!world.isPaused(), "value check: re-paused world not restored");
        } else {
            require(world.isPaused(), "foreign pause undone on stop");
        }
        world.setPaused(false);
        Universe.get().getWorlds().remove(world.getName());

        World other = addWorld("pause-foreign-after-check");
        IdleWorldPauseService second = pauseService(null);
        pauseCheck(second, other);
        other.setPaused(false);
        other.players.add(new PlayerRef(new ChunkTracker()));
        pauseCheck(second, other); // claim dropped: unpaused and no longer idle
        other.setPaused(true); // another plugin
        stopPause(second, other);
        require(other.isPaused(), "foreign pause after a dropped claim undone on stop");
        Universe.get().getWorlds().remove(other.getName());
    }

    private static void worldPauseStopUndoesOnlyOwn() throws Exception {
        World own = addWorld("pause-own");
        World foreign = addWorld("pause-foreign-owner");
        foreign.setPaused(true);
        IdleWorldPauseService service = pauseService(null);
        call(service, "execute");
        own.drain();
        foreign.drain();
        require(own.isPaused(), "empty world not paused");
        service.unregisterService();
        own.drain();
        foreign.drain();
        require(!own.isPaused(), "own pause not undone on stop");
        require(foreign.isPaused(), "foreign pause undone on stop");
        Universe.get().getWorlds().remove(own.getName());
        Universe.get().getWorlds().remove(foreign.getName());
    }

    private static IdleWorldPauseService pauseService(ChunkLoaderService loaders) throws Exception {
        IdleWorldPauseConfig.get().setValue(IdleWorldPauseConfig.ENABLED, true);
        IdleWorldPauseService service = new IdleWorldPauseService();
        service.setChunkLoaderService(loaders);
        service.registerService();
        ((ServiceLoop) get(service, "task")).cancel();
        return service;
    }

    private static void pauseCheck(IdleWorldPauseService service, World world) throws Exception {
        call(service, "execute");
        world.drain();
    }

    private static void stopPause(IdleWorldPauseService service, World world) {
        service.unregisterService();
        world.drain();
    }

    private static World addWorld(String name) {
        World world = new World(name);
        Universe.get().getWorlds().put(name, world);
        return world;
    }

    // ---- Shared

    private static final class Fixture {
        final World world;
        final ChunkTracker tracker = new ChunkTracker();
        final Player player = new Player();
        final PlayerRef ref = new PlayerRef(tracker);

        Fixture(String name) {
            world = addWorld(name);
            player.tracker = tracker;
            player.setClientViewRadius(12);
            tracker.setMinLoadedRadius(6);
            ref.reference = new Ref<>(world.getEntityStore(), player);
            world.players.add(ref);
            Universe.get().getPlayers().add(ref);
        }

        void idle(IdlePlayerService service) throws Exception {
            call(service, "evaluatePlayers");
            Object state = ((Map<?, ?>) get(service, "playerStates")).get(ref.getUuid());
            set(state, "lastActivityMs", 0L);
            call(service, "evaluatePlayers");
            world.drain();
            require(service.isIdle(ref.getUuid()), "player not idle");
        }

        void wake(IdlePlayerService service) throws Exception {
            ref.transform.getPosition().x += 5;
            call(service, "evaluatePlayers");
            world.drain();
        }

        void close() {
            world.players.clear();
            Universe.get().getPlayers().remove(ref);
            Universe.get().getWorlds().remove(world.getName());
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object get(Object target, String name) throws Exception {
        return field(target.getClass(), name).get(target);
    }

    private static void set(Object target, String name, Object value) throws Exception {
        field(target.getClass(), name).set(target, value);
    }

    private static void call(Object target, String name) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(target);
    }
}
