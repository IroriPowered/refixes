package cc.irori.refixes.service;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.config.impl.DiagnosticsConfig;
import cc.irori.refixes.config.impl.IdlePlayerHandlerConfig;
import cc.irori.refixes.config.impl.IdleWorldPauseConfig;
import cc.irori.refixes.config.impl.PerPlayerHotRadiusConfig;
import cc.irori.refixes.early.util.RefixesScheduler;
import cc.irori.refixes.jfr.RefixesEvents;
import cc.irori.refixes.util.HeapPressureMonitor;
import cc.irori.refixes.util.PlayerRadiusRevisions;
import cc.irori.refixes.util.ServiceLoop;
import cc.irori.refixes.util.TpsUtil;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.HytaleServerConfig;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.setup.ViewRadius;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems.EntityViewer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordingFile;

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
        idleConnectionReplacement();
        idleQueuedMovementAndStop();
        idleTransferAndLostWork();
        idleKeepsNestedMinimum();
        hotRadiusShrinksAndRestores();
        hotRadiusForeignWriteBecomesCeiling();
        hotRadiusForeignWriteKeptOnStop();
        hotLatestTargetAndEvents();
        memoryGuardRestores();
        memoryGuardKeepsForeignWrite();
        memoryGuardMarkerRace(9);
        if (mixins) memoryGuardMarkerRace(12);
        memoryGuardSaveRace();
        memoryGuardFatalCleanup();
        memoryGuardCrashAndOfflineEdits();
        memoryGuardLegacyMarker();
        memoryGuardWaitAndFloor();
        memoryGuardDoesNotBlockTimer();
        memoryGuardWriteFailures();
        worldPauseCycle();
        worldPauseMixedCase();
        worldPauseForeignUnpause();
        worldPauseStopUndoesOnlyOwn();
        worldPauseRemovalConditions();
        System.out.println("RadiusOwnershipRegression passed (" + (mixins ? "with" : "without") + " ownership Mixins)");
    }

    private static void idleCycleRestores() throws Exception {
        Fixture f = new Fixture("idle-cycle");
        IdlePlayerService service = idleService();
        f.idle(service);
        require(f.player.getClientViewRadius() == 4, "idle view radius not applied: " + f.player.getClientViewRadius());
        f.requireEntityRadius("idle");
        require(f.tracker.getMaxHotLoadedRadius() == 3, "idle hot radius not applied");
        require(f.tracker.getMinLoadedRadius() == 2, "idle minimum loaded radius not applied");
        f.wake(service);
        require(f.player.getClientViewRadius() == 12, "view radius not restored: " + f.player.getClientViewRadius());
        f.requireEntityRadius("wake");
        require(f.ref.packetHandler.sent.isEmpty(), "idle handler sent a view radius packet: " + f.ref.packetHandler.sent);
        require(f.tracker.getMaxHotLoadedRadius() == 8, "hot radius not restored");
        require(f.tracker.getMinLoadedRadius() == 6, "minimum loaded radius not restored");
        service.unregisterService();
        f.close();
    }

    private static void idleKeepsForeignWrites() throws Exception {
        Fixture f = new Fixture("idle-foreign");
        IdlePlayerService service = idleService();
        f.idle(service);
        f.player.setClientViewRadius(10);
        f.tracker.setMaxHotLoadedRadius(5);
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
        f.player.setClientViewRadius(4);
        f.wake(service);
        int expected = mixins ? 4 : 12;
        require(
                f.player.getClientViewRadius() == expected,
                "same-value foreign write: expected " + expected + ", got " + f.player.getClientViewRadius());
        service.unregisterService();
        f.close();
    }

    private static void idleConnectionReplacement() throws Exception {
        Fixture old = new Fixture("idle-old");
        IdlePlayerService service = idleService();
        old.idle(service);
        old.ref.transform.getPosition().x += 5;
        call(service, "evaluatePlayers");
        Universe.get().getPlayers().remove(old.ref);
        Fixture replacement = new Fixture("idle-replacement", old.ref.getUuid());
        replacement.player.setClientViewRadius(4);
        replacement.tracker.setMaxHotLoadedRadius(3);
        replacement.tracker.setMinLoadedRadius(2);
        require(!service.isIdle(replacement.ref.getUuid()), "new connection inherited old idle status");
        call(service, "evaluatePlayers");
        old.world.drain();
        service.unregisterService();
        replacement.world.drain();
        require(old.player.getClientViewRadius() == 4, "stale wake ran after disconnect");
        require(replacement.player.getClientViewRadius() == 4 && replacement.tracker.getMaxHotLoadedRadius() == 3
                        && replacement.tracker.getMinLoadedRadius() == 2,
                "new connection received old connection's restore");
        old.close();
        replacement.close();
    }

    private static void idleQueuedMovementAndStop() throws Exception {
        Fixture f = new Fixture("idle-move");
        IdlePlayerService service = idleService();
        f.queueIdle(service);
        f.wake(service);
        require(f.player.getClientViewRadius() == 12 && !service.isIdle(f.ref.getUuid()),
                "movement did not cancel queued idle apply");
        f.queueIdle(service);
        f.ref.head.y += 1;
        f.world.drain();
        require(f.tracker.getMaxHotLoadedRadius() == 8 && !service.isIdle(f.ref.getUuid()),
                "camera movement between poll and world task ignored");
        f.queueIdle(service);
        service.unregisterService();
        service.registerService();
        ((ServiceLoop) get(service, "task")).cancel();
        f.world.drain();
        require(f.player.getClientViewRadius() == 12 && !service.isIdle(f.ref.getUuid()),
                "stopped generation applied idle settings after restart");
        service.unregisterService();
        f.close();
    }

    private static void idleTransferAndLostWork() throws Exception {
        Fixture f = new Fixture("idle-transfer");
        IdlePlayerService service = idleService();
        f.queueIdle(service);
        World before = f.world;
        f.transfer("idle-destination");
        call(service, "evaluatePlayers");
        before.drain();
        f.world.drain();
        require(!service.isIdle(f.ref.getUuid()) && f.player.getClientViewRadius() == 12,
                "old world request followed the connection across transfer");
        f.queueIdle(service);
        f.queue().clear();
        for (int i = 0; i < 3; i++) call(service, "evaluatePlayers");
        f.world.drain();
        require(f.player.getClientViewRadius() == 4, "lost apply left the connection pending forever");
        f.ref.transform.getPosition().x += 5;
        call(service, "evaluatePlayers");
        f.queue().clear();
        for (int i = 0; i < 3; i++) call(service, "evaluatePlayers");
        f.world.drain();
        require(f.player.getClientViewRadius() == 12, "lost wake required more movement");
        f.idle(service);
        f.ref.transform.getPosition().x += 5;
        call(service, "evaluatePlayers");
        World previous = f.world;
        f.transfer("idle-final");
        call(service, "evaluatePlayers");
        previous.drain();
        f.world.drain();
        require(f.tracker.getMaxHotLoadedRadius() == 8 && f.player.getClientViewRadius() == 12,
                "pending wake failed to follow player to the destination world");
        service.unregisterService();
        f.close();
    }

    private static void idleKeepsNestedMinimum() throws Exception {
        Fixture f = new Fixture("idle-stream");
        f.player.chunkStreaming = true;
        IdlePlayerService service = idleService();
        f.idle(service);
        f.tracker.setMinLoadedRadius(7);
        long revision = PlayerRadiusRevisions.min(f.tracker);
        f.wake(service);
        require(f.player.getClientViewRadius() == 12 && f.tracker.getMinLoadedRadius() == 7
                        && PlayerRadiusRevisions.min(f.tracker) == revision,
                "wake setter clobbered the foreign minimum or its ownership");
        if (mixins) {
            f.player.setClientViewRadius(10);
            require(f.tracker.getMinLoadedRadius() == 11, "normal ChunkStreaming tail suppressed after wake");
            f.idle(service);
            f.tracker.setMinLoadedRadius(2);
            f.wake(service);
            require(f.tracker.getMinLoadedRadius() == 2, "same-value foreign minimum lost during nested wake");
            f.idle(service);
            f.player.setClientViewRadius(8);
            f.wake(service);
            require(f.player.getClientViewRadius() == 8 && f.tracker.getMinLoadedRadius() == 9,
                    "foreign view setter's own derived minimum lost");
        }
        service.unregisterService();
        f.close();
    }

    private static IdlePlayerService idleService() throws Exception {
        IdlePlayerService service = new IdlePlayerService();
        service.registerService();
        ((ServiceLoop) get(service, "task")).cancel();
        return service;
    }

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

    private static void hotLatestTargetAndEvents() throws Exception {
        Fixture f = new Fixture("hot-queue");
        f.tracker.setMaxHotLoadedRadius(5);
        PerPlayerHotRadiusService service = hotService();
        TpsUtil.tps = 10;
        call(service, "checkAndAdjust");
        TpsUtil.tps = 30;
        call(service, "checkAndAdjust");
        require(f.queue().size() == 1, "hot checks accumulated in a busy world");
        f.world.drain();
        require(f.tracker.getMaxHotLoadedRadius() == 3, "queued task applied stale low-TPS target");
        adjust(service, f);
        adjust(service, f);
        require(f.tracker.getMaxHotLoadedRadius() == 5, "hot radius did not reach cap");
        DiagnosticsConfig.get().setValue(DiagnosticsConfig.JFR_EVENTS, true);
        Path recording = Files.createTempFile("radius-events-", ".jfr");
        try (Recording events = new Recording()) {
            events.enable("refixes.Action");
            events.start();
            RefixesEvents.start("test");
            try {
                for (int i = 0; i < 3; i++) adjust(service, f);
                require(f.tracker.getMaxHotLoadedRadius() == 5 && service.getCurrentTargetRadius() == 8,
                        "target gauge must follow demand while the tracker respects a lower cap");
                TpsUtil.tps = 10;
                adjust(service, f);
                events.stop();
                events.dump(recording);
            } finally {
                RefixesEvents.stop();
            }
            List<String> actions = RecordingFile.readAllEvents(recording).stream()
                    .filter(event -> event.getEventType().getName().equals("refixes.Action"))
                    .filter(event -> event.getString("category").equals("PerPlayerHotRadius"))
                    .map(event -> event.getString("message")).toList();
            require(actions.size() == 1 && actions.getFirst().contains("target 2")
                            && actions.getFirst().contains("players changed 1"),
                    "unchanged capped players counted as adjustments: " + actions);
        } finally {
            Files.deleteIfExists(recording);
        }
        f.world.players.clear();
        call(service, "checkAndAdjust");
        require(service.getCurrentTargetRadius() == 8, "empty server retained stale low-TPS target");
        f.world.players.add(f.ref);
        stopHot(service, f);
        require(f.tracker.getMaxHotLoadedRadius() == 5, "hot stop lost the original cap");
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

    private static void memoryGuardRestores() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        Fixture f = new Fixture("memory-cycle");
        require(!Files.exists(RESTORE), "guard wrote a marker before reducing anything");
        pressure(service);
        f.world.drain();
        require(config().getMaxViewRadius() == 9, "pressure did not lower: " + config().getMaxViewRadius());
        f.requireMaxSync("lower", 9);
        require(Files.exists(RESTORE), "pressure did not persist recovery state");
        healthyInterval(service);
        call(service, "recoverViewRadius");
        f.world.drain();
        require(config().getMaxViewRadius() == 10, "recovery did not raise: " + config().getMaxViewRadius());
        f.requireMaxSync("raise", 10);
        HytaleServer.get().shuttingDown = true;
        try {
            service.unregisterService();
        } finally {
            HytaleServer.get().shuttingDown = false;
        }
        require(HytaleServerConfig.savedRadius == 12, "server shutdown did not durably restore the guard");
        f.world.drain();
        require(config().getMaxViewRadius() == 12, "stop did not restore: " + config().getMaxViewRadius());
        f.requireMaxSync("restore", 12);
        require(!Files.exists(RESTORE), "restore file left after a clean stop");
        f.close();
    }

    private static void memoryGuardKeepsForeignWrite() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        pressure(service);
        config().setMaxViewRadius(10);
        healthyInterval(service);
        call(service, "recoverViewRadius");
        require(config().getMaxViewRadius() == 10, "foreign max view radius overwritten: " + config().getMaxViewRadius());
        require(!Files.exists(RESTORE), "foreign value still claimed by recovery marker");
        pressure(service);
        require(config().getMaxViewRadius() == 7, "pressure ignored the new baseline: " + config().getMaxViewRadius());
        service.unregisterService();
        require(config().getMaxViewRadius() == 10, "stop did not restore the foreign baseline");
        require(!Files.exists(RESTORE), "restore file left after a clean stop");
    }

    private static void memoryGuardMarkerRace(int foreign) throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        HytaleServerConfig server = config();
        Method setRadius = service.getClass().getDeclaredMethod("setMemoryViewRadius", HytaleServerConfig.class, int.class);
        setRadius.setAccessible(true);
        Object memoryLock = get(service, "memoryLock");
        FutureTask<Boolean> commit = new FutureTask<>(() -> {
            synchronized (memoryLock) {
                return (boolean) setRadius.invoke(service, server, 9);
            }
        });
        CountDownLatch prepared = new CountDownLatch(1);
        FutureTask<Void> command = new FutureTask<>(() -> {
            synchronized (server) {
                Thread.startVirtualThread(commit);
                require(prepared.await(5, TimeUnit.SECONDS), "marker write waited for the config monitor");
                server.setMaxViewRadius(foreign);
            }
            return null;
        });
        require(!Files.exists(RESTORE), "unexpected marker before first adjustment");
        Thread.startVirtualThread(command);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!Files.exists(RESTORE) && !commit.isDone() && System.nanoTime() < deadline) Thread.sleep(5);
        boolean written = Files.exists(RESTORE);
        prepared.countDown();
        command.get(3, TimeUnit.SECONDS);
        boolean applied = commit.get(3, TimeUnit.SECONDS);
        require(written && !applied && !Files.exists(RESTORE), "optimistic marker claimed a racing command");
        service.unregisterService();
        require(server.getMaxViewRadius() == foreign, "stop overwrote the command that won the marker race");
    }

    private static void memoryGuardSaveRace() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        HytaleServerConfig server = config();
        server.saveGate = new CompletableFuture<>();
        FutureTask<Void> adjustment = new FutureTask<>(() -> {
            pressure(service);
            return null;
        });
        int foreign = mixins ? 9 : 10;
        Thread.startVirtualThread(adjustment);
        try {
            require(server.saveStarted.get(3, TimeUnit.SECONDS) == 9, "reduction save never started");
            server.setMaxViewRadius(foreign);
        } finally {
            server.saveGate.complete(null);
        }
        adjustment.get(3, TimeUnit.SECONDS);
        require(!Files.exists(RESTORE), "settled marker claimed a command that raced the config save");
        service.unregisterService();
        require(server.getMaxViewRadius() == foreign, "stop overwrote a command during the save");
    }

    private static void memoryGuardFatalCleanup() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        pressure(service);
        HytaleServerConfig server = config();
        server.saveGate = new CompletableFuture<>();
        ServiceLoop loop = (ServiceLoop) get(service, "task");
        try {
            synchronized (get(service, "memoryLock")) {
                loop.guard(() -> { throw new NoSuchMethodError("radius regression"); }).run();
                RefixesScheduler.get().submit(() -> {}).get(3, TimeUnit.SECONDS);
            }
            require(server.saveStarted.get(3, TimeUnit.SECONDS) == 12, "fatal stop skipped restoration");
            RefixesScheduler.get().submit(() -> {}).get(3, TimeUnit.SECONDS);
            require(Files.exists(RESTORE), "fatal stop discarded the marker before the save finished");
        } finally {
            server.saveGate.complete(null);
        }
        synchronized (service) {
            require(HytaleServerConfig.savedRadius == 12 && !Files.exists(RESTORE), "fatal stop lost the restore");
        }
    }

    private static void memoryGuardCrashAndOfflineEdits() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        pressure(service);
        pressure(service);
        int lowered = config().getMaxViewRadius();
        require(lowered == 6, "two pressure steps did not lower to 6");
        byte[] marker = Files.readAllBytes(RESTORE);
        service.unregisterService();
        for (int loaded : new int[] {lowered, 9, 5, 14, 12}) {
            Files.write(RESTORE, marker);
            HytaleServer.get().config = new HytaleServerConfig(loaded);
            PerPlayerHotRadiusService.restoreSavedViewRadius();
            int expected = loaded == lowered ? 12 : loaded;
            require(config().getMaxViewRadius() == expected && !Files.exists(RESTORE),
                    "crash recovery changed offline edit or missed owned value " + loaded);
        }
        if (mixins) {
            Files.write(RESTORE, marker);
            HytaleServer.get().config = new HytaleServerConfig(lowered);
            config().setMaxViewRadius(lowered);
            PerPlayerHotRadiusService.restoreSavedViewRadius();
            require(config().getMaxViewRadius() == lowered && !Files.exists(RESTORE),
                    "pre-setup same-value admin change overwritten");
            service = memoryService(12);
            pressure(service);
            config().setMaxViewRadius(9);
            service.unregisterService();
            require(config().getMaxViewRadius() == 9 && !Files.exists(RESTORE),
                    "same-value foreign write restored on stop");
        }
    }

    private static void memoryGuardLegacyMarker() throws Exception {
        for (int loaded : new int[] {32, 10}) {
            Files.writeString(RESTORE, "32");
            HytaleServer.get().config = new HytaleServerConfig(loaded);
            PerPlayerHotRadiusService.restoreSavedViewRadius();
            require(config().getMaxViewRadius() == loaded && !Files.exists(RESTORE),
                    "legacy marker overwrote an operator value or survived cleanup");
        }
        PerPlayerHotRadiusService service = memoryService(32);
        HytaleServer.get().shuttingDown = true;
        try {
            service.unregisterService();
        } finally {
            HytaleServer.get().shuttingDown = false;
        }
        require(!Files.exists(RESTORE), "clean server shutdown left a spurious 32 marker");
    }

    private static void memoryGuardWaitAndFloor() throws Exception {
        PerPlayerHotRadiusService service = memoryService(4);
        pressure(service);
        healthyInterval(service);
        call(service, "onMemoryPressure");
        call(service, "recoverViewRadius");
        require(config().getMaxViewRadius() == 3, "throttled pressure permitted early recovery or descent");
        pressure(service);
        require(config().getMaxViewRadius() == 2, "repeated pressure stopped descent");
        healthyInterval(service);
        pressure(service);
        call(service, "recoverViewRadius");
        require(config().getMaxViewRadius() == 2, "pressure at minimum did not reset the healthy interval");
        healthyInterval(service);
        call(service, "recoverViewRadius");
        call(service, "recoverViewRadius");
        require(config().getMaxViewRadius() == 3, "recovery did not wait a full interval between steps");
        healthyInterval(service);
        call(service, "recoverViewRadius");
        require(config().getMaxViewRadius() == 4 && !Files.exists(RESTORE), "fully recovered radius still claimed");
        service.unregisterService();
    }

    private static void memoryGuardDoesNotBlockTimer() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        PerPlayerHotRadiusConfig.get().setValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED, true);
        try {
            pressure(service);
            healthyInterval(service);
            var pending = (java.util.concurrent.atomic.AtomicBoolean) get(service, "recoveryQueued");
            var timer = new java.util.concurrent.FutureTask<Void>(() -> {
                for (int i = 0; i < 10; i++) call(service, "scheduleRecovery");
                return null;
            });
            synchronized (get(service, "memoryLock")) {
                Thread.startVirtualThread(timer);
                timer.get(3, TimeUnit.SECONDS);
                require(pending.get() && config().getMaxViewRadius() == 9, "recovery escaped the adjustment lock");
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (pending.get() && System.nanoTime() < deadline) Thread.sleep(5);
            require(!pending.get() && HytaleServerConfig.savedRadius == 10, "queued recovery did not save one step");
        } finally {
            PerPlayerHotRadiusConfig.get().setValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED, false);
            service.unregisterService();
        }
    }

    private static void memoryGuardWriteFailures() throws Exception {
        PerPlayerHotRadiusService service = memoryService(12);
        Files.createDirectory(RESTORE);
        try {
            pressure(service);
            require(config().getMaxViewRadius() == 12, "guard reduced despite failed marker write");
        } finally {
            Files.delete(RESTORE);
        }
        pressure(service);
        HytaleServerConfig.failSave = true;
        try {
            service.unregisterService();
            require(Files.exists(RESTORE) && HytaleServerConfig.savedRadius == 9,
                    "failed shutdown config save discarded the only recovery copy");
        } finally {
            HytaleServerConfig.failSave = false;
        }
        HytaleServer.get().config = new HytaleServerConfig(HytaleServerConfig.savedRadius);
        PerPlayerHotRadiusService.restoreSavedViewRadius();
        require(HytaleServerConfig.savedRadius == 12 && !Files.exists(RESTORE), "failed shutdown did not recover");
    }

    private static PerPlayerHotRadiusService memoryService(int radius) throws Exception {
        HytaleServer.get().config = new HytaleServerConfig(radius);
        PerPlayerHotRadiusConfig.get().setValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED, true);
        try {
            PerPlayerHotRadiusService service = hotService();
            ((HeapPressureMonitor) get(service, "heapMonitor")).stop();
            return service;
        } finally {
            PerPlayerHotRadiusConfig.get().setValue(PerPlayerHotRadiusConfig.MEMORY_GUARD_ENABLED, false);
        }
    }

    private static void pressure(PerPlayerHotRadiusService service) throws Exception {
        set(service, "lastDecreaseNanos", System.nanoTime() - TimeUnit.MINUTES.toNanos(2));
        call(service, "onMemoryPressure");
    }

    private static void healthyInterval(PerPlayerHotRadiusService service) throws Exception {
        ((AtomicLong) get(service, "lastPressureOrRecoveryNanos")).set(System.nanoTime() - TimeUnit.MINUTES.toNanos(2));
    }

    private static HytaleServerConfig config() {
        return HytaleServer.get().getConfig();
    }

    private static void worldPauseCycle() throws Exception {
        World world = addWorld("pause-cycle");
        ChunkLoaderService loaders = new ChunkLoaderService();
        IdleWorldPauseService service = pauseService(loaders);
        pauseCheck(service, world);
        require(world.isPaused(), "empty world not paused");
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

    private static void worldPauseMixedCase() throws Exception {
        World world = new World("MixedCase");
        Universe.get().getWorlds().put("mixedcase", world);
        ChunkLoaderService loaders = new ChunkLoaderService();
        IdleWorldPauseService service = pauseService(loaders);
        pauseCheck(service, world);
        pauseCheck(service, world);
        require(world.isPaused(), "empty mixed-case world not paused");
        loaders.kept.add(world.getName());
        pauseCheck(service, world);
        require(!world.isPaused(), "second poll lost the mixed-case world claim before loader resume");
        loaders.kept.clear();
        pauseCheck(service, world);
        pauseCheck(service, world);
        stopPause(service, world);
        require(!world.isPaused(), "mixed-case world stayed paused after unregister");
        Universe.get().getWorlds().remove("mixedcase");
    }

    private static void worldPauseForeignUnpause() throws Exception {
        World world = addWorld("pause-foreign");
        IdleWorldPauseService service = pauseService(null);
        pauseCheck(service, world);
        require(world.isPaused(), "empty world not paused");
        world.setPaused(false);
        world.drain();
        require(!world.isPaused(), "foreign unpause undone without a check");
        pauseCheck(service, world);
        require(world.isPaused(), "idle world not paused again by the normal rule");
        world.setPaused(false);
        pauseCheck(service, world);
        world.setPaused(true);
        stopPause(service, world);
        if (!mixins) {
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
        pauseCheck(second, other);
        other.setPaused(true);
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

    private static void worldPauseRemovalConditions() throws Exception {
        World world = addWorld("pause-removal");
        InstanceWorldConfig instance = new InstanceWorldConfig();
        world.getWorldConfig().instance = instance;
        IdleWorldPauseService service = pauseService(null);
        pauseCheck(service, world);
        require(world.isPaused(), "empty instance without removal conditions not paused");
        instance.setRemovalConditions(store -> false);
        pauseCheck(service, world);
        require(!world.isPaused(), "paused instance not resumed after it gained a removal condition");
        pauseCheck(service, world);
        require(!world.isPaused(), "instance with a removal condition paused");
        instance.setRemovalConditions();
        call(service, "execute");
        instance.setRemovalConditions(store -> false);
        world.drain();
        require(!world.isPaused(), "instance paused after it gained a removal condition during the check");
        world.setPaused(true);
        pauseCheck(service, world);
        require(world.isPaused(), "pause by another plugin undone for a removal condition");
        stopPause(service, world);
        Universe.get().getWorlds().remove(world.getName());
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

    private static final class Fixture {
        World world;
        final ChunkTracker tracker = new ChunkTracker();
        final Player player = new Player();
        final PlayerRef ref;
        final EntityViewer viewer = new EntityViewer(12 * 32);

        Fixture(String name) {
            this(name, UUID.randomUUID());
        }

        Fixture(String name, UUID uuid) {
            ref = new PlayerRef(tracker, uuid);
            world = addWorld(name);
            player.tracker = tracker;
            player.setClientViewRadius(12);
            tracker.setMinLoadedRadius(6);
            ref.reference = new Ref<>(world.getEntityStore(), player);
            ref.reference.components.put(EntityViewer.getComponentType(), viewer);
            world.players.add(ref);
            Universe.get().getPlayers().add(ref);
        }

        Queue<?> queue() throws Exception {
            return (Queue<?>) get(world, "queue");
        }

        void transfer(String name) {
            world.players.remove(ref);
            Universe.get().getWorlds().remove(world.getName());
            world = addWorld(name);
            ref.reference = new Ref<>(world.getEntityStore(), player);
            ref.reference.components.put(EntityViewer.getComponentType(), viewer);
            world.players.add(ref);
        }

        void queueIdle(IdlePlayerService service) throws Exception {
            call(service, "evaluatePlayers");
            Object state = ((Map<?, ?>) get(service, "playerStates")).get(ref.getUuid());
            set(state, "lastActivityNanos", System.nanoTime() - TimeUnit.DAYS.toNanos(1));
            call(service, "evaluatePlayers");
            require(!queue().isEmpty(), "idle apply was not queued");
        }

        void idle(IdlePlayerService service) throws Exception {
            queueIdle(service);
            world.drain();
            require(service.isIdle(ref.getUuid()), "player not idle");
        }

        void wake(IdlePlayerService service) throws Exception {
            ref.transform.getPosition().x += 5;
            call(service, "evaluatePlayers");
            world.drain();
        }

        void requireEntityRadius(String step) {
            require(
                    viewer.viewRadiusBlocks == player.getViewRadius() * 32,
                    step + ": entity view radius " + viewer.viewRadiusBlocks + " for view radius " + player.getViewRadius());
        }

        void requireMaxSync(String step, int max) {
            requireEntityRadius(step);
            List<ToClientPacket> sent = ref.packetHandler.sent;
            require(
                    !sent.isEmpty() && sent.getLast() instanceof ViewRadius packet && packet.value == max * 32,
                    step + ": max view radius " + max + " not sent to the client: " + sent);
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
