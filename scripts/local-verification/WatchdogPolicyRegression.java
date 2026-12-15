package cc.irori.refixes.service;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.config.impl.WatchdogConfig;
import cc.irori.refixes.config.impl.WatchdogRecoveryConfig;
import cc.irori.refixes.listener.CrashRecoveryNotice;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.config.CrashRecoveryConfig;
import com.hypixel.hytale.server.core.universe.world.WorldCrashRecovery;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import org.bson.BsonDocument;
import org.bson.BsonString;

public final class WatchdogPolicyRegression {
    public static void main(String[] args) throws Exception {
        try {
            verify();
        } catch (Throwable failure) {
            failure.printStackTrace(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err)));
            throw failure;
        }
    }

    private static void verify() {
        WatchdogConfig diagnostics = WatchdogConfig.get();
        WatchdogRecoveryConfig recovery = WatchdogRecoveryConfig.get();
        var actions = java.util.List.of(WatchdogRecoveryConfig.SHUTDOWN_ON_DEFAULT_WORLD_CRASH,
                WatchdogRecoveryConfig.HALT_ON_SHUTDOWN_TIMEOUT);
        diagnostics.setValue(WatchdogConfig.ENABLED, true);
        require(diagnostics.shouldRegisterService(), "Enabled diagnostics did not start the watchdog");
        diagnostics.setValue(WatchdogConfig.ENABLED, false);
        for (var action : actions) recovery.setValue(action, false);
        require(!diagnostics.shouldRegisterService(), "Disabled diagnostics started idle watchdog");
        for (var action : actions) {
            recovery.setValue(action, true);
            require(diagnostics.shouldRegisterService(), "Recovery requires diagnostics enabled: " + action.name());
            recovery.setValue(action, false);
        }
        verifyCrashPolicy();
        System.out.println("WatchdogPolicyRegression passed");
    }

    private static void verifyCrashPolicy() {
        CrashRecoveryConfig unset = new CrashRecoveryConfig();
        CrashRecoveryConfig reload = crashRecovery("Reload");
        CrashRecoveryConfig none = crashRecovery("None");
        CrashRecoveryConfig shutdown = crashRecovery("Shutdown");
        require(DefaultWorldCrashPolicy.resolve(null, null, false, false) == WorldCrashRecovery.Reload,
                "A dedicated server reloads its default world by default");
        require(DefaultWorldCrashPolicy.resolve(null, null, true, false) == WorldCrashRecovery.None,
                "Singleplayer does not reload its default world by default");
        require(DefaultWorldCrashPolicy.resolve(unset, WorldCrashRecovery.Shutdown, false, false)
                        == WorldCrashRecovery.Shutdown,
                "A world block without a mode must use the server default");
        require(DefaultWorldCrashPolicy.resolve(none, WorldCrashRecovery.Reload, false, false) == WorldCrashRecovery.None,
                "The world's mode must win over the server default");
        require(DefaultWorldCrashPolicy.resolve(reload, null, true, false) == WorldCrashRecovery.Reload,
                "The world's mode must win over the singleplayer default");
        require(DefaultWorldCrashPolicy.resolve(reload, null, false, true) == WorldCrashRecovery.None,
                "Hytale never reloads a world that is deleted on removal");
        require(DefaultWorldCrashPolicy.resolve(shutdown, null, false, true) == WorldCrashRecovery.Shutdown,
                "Deletion on removal must not hide Hytale's own shutdown");

        CrashRecoveryConfig server = new CrashRecoveryConfig();
        long timeout = 30_000;
        require(DefaultWorldCrashPolicy.deferralMillis(null, server, false, false, timeout) == 3 * (5_000 + timeout),
                "A default reload policy must give 3 attempts of 5 seconds plus the stall timeout");
        CrashRecoveryConfig tuned = CrashRecoveryConfig.CODEC.decode(
                new BsonDocument("MaxAttempts", new org.bson.BsonInt32(5))
                        .append("RetryDelaySeconds", new org.bson.BsonInt32(60)),
                new ExtraInfo());
        require(DefaultWorldCrashPolicy.deferralMillis(tuned, server, false, false, timeout) == 5 * (60_000 + timeout),
                "The world's own CrashRecovery numbers must bound the wait");
        require(DefaultWorldCrashPolicy.deferralMillis(null, crashRecovery("Shutdown"), false, false, timeout) == -1,
                "A server policy that does not reload must not defer");
        require(DefaultWorldCrashPolicy.deferralMillis(reload, server, false, true, timeout) == -1,
                "A world deleted on removal must not defer");
        require(DefaultWorldCrashPolicy.deferralMillis(null, server, true, false, timeout) == -1,
                "Singleplayer must not defer by default");
        neverStartedReplacement();
        stallDiagnostics();
        delayedProbes();
        replacementProbes();
        dumpBatches();
    }

    private static void stallDiagnostics() {
        WatchdogConfig diagnostics = WatchdogConfig.get();
        WatchdogRecoveryConfig recovery = WatchdogRecoveryConfig.get();
        require(diagnostics.getValue(WatchdogConfig.STALL_WORLDS).length == 0,
                "Stall diagnostics for other worlds must be off by default");
        diagnostics.setValue(WatchdogConfig.ENABLED, false);
        recovery.setValue(WatchdogRecoveryConfig.SHUTDOWN_ON_DEFAULT_WORLD_CRASH, false);
        recovery.setValue(WatchdogRecoveryConfig.HALT_ON_SHUTDOWN_TIMEOUT, false);
        diagnostics.setValue(WatchdogConfig.STALL_WORLDS, new String[] {"arena"});
        require(diagnostics.shouldRegisterService(), "Selected stall worlds did not start the watchdog");
        diagnostics.setValue(WatchdogConfig.STALL_WORLDS, new String[0]);
        diagnostics.setValue(WatchdogConfig.ENABLED, true);
        recovery.setValue(WatchdogRecoveryConfig.SHUTDOWN_ON_DEFAULT_WORLD_CRASH, true);
        String[] all = CrashRecoveryNotice.stallWorlds(java.util.List.of());
        require(java.util.Arrays.equals(all, new String[] {"*"}),
                "AutoRestartWorlds with an empty filter must migrate to every world: " + java.util.Arrays.toString(all));
        String[] named = CrashRecoveryNotice.stallWorlds(java.util.List.of("arena", "mines"));
        require(java.util.Arrays.equals(named, new String[] {"arena", "mines"}),
                "AutoRestartingWorldFilter must migrate to StallWorlds: " + java.util.Arrays.toString(named));
        require(WatchdogService.stallWatched("survival", all, "default")
                        && !WatchdogService.stallWatched("default", all, "default")
                        && !WatchdogService.stallWatched("instance-Dungeon-1", all, "default"),
                "* must select every world but the default world and instances");
        require(WatchdogService.stallWatched("Arena", new String[] {" arena "}, "default")
                        && !WatchdogService.stallWatched("survival", new String[] {"arena"}, "default")
                        && WatchdogService.stallWatched("instance-Dungeon-1", new String[] {"instance-Dungeon-1"}, "default"),
                "Named stall worlds must match by name, instances included");
    }

    private static void delayedProbes() {
        AtomicLong clock = new AtomicLong();
        var probes = new WatchdogService.Heartbeats<DelayedWorld>(clock::get);
        DelayedWorld arena = new DelayedWorld("arena");
        DelayedWorld survival = new DelayedWorld("survival");
        for (long now = 0; now <= 60_000; now += 5_000) {
            probes.expect(arena, now);
            probes.expect(survival, now);
            probes.finishPoll();
            clock.set(now);
            survival.answer();
            if (now == 30_000) {
                require(probes.stalled(now, 30_000).isEmpty(), "A stall was reported before ThreadTimeoutMs");
                var stalled = probes.stalled(now + 1, 30_000);
                require(stalled.size() == 1 && stalled.get(arena) == 30_001L,
                        "Only the world without a heartbeat for ThreadTimeoutMs must be reported");
            }
        }
        require(arena.queue.size() == 1, "A stalled world accumulated watchdog tasks");
        require(probes.stalled(60_001, 30_000).isEmpty(), "A stalled world was reported twice within ThreadTimeoutMs");
        require(probes.stalled(60_002, 30_000).containsKey(arena), "A world that stays stalled must be reported again");
        clock.set(61_000);
        arena.answer();
        require(!probes.stalled(80_000, 30_000).containsKey(arena), "An answering world kept being reported");
        arena.reject = true;
        try {
            probes.expect(arena, 81_000);
            throw new AssertionError("A recovered world did not receive another probe");
        } catch (RejectedExecutionException expected) {
            arena.reject = false;
        }
        probes.expect(arena, 86_000);
        probes.finishPoll();
        require(arena.queue.size() == 1, "A rejected probe blocked subsequent requests");
        require(probes.stalled(91_001, 30_000).containsKey(arena), "A rejection restarted the timeout");
        probes.finishPoll();
        require(probes.stalled(500_000, 30_000).isEmpty(), "A world no longer watched was reported");
    }

    private static void replacementProbes() {
        AtomicLong clock = new AtomicLong();
        var probes = new WatchdogService.Heartbeats<DelayedWorld>(clock::get);
        DelayedWorld old = new DelayedWorld("arena");
        DelayedWorld current = new DelayedWorld("arena");
        probes.expect(old, 0);
        probes.finishPoll();
        probes.expect(current, 25_000);
        probes.finishPoll();
        require(current.queue.size() == 1 && probes.stalled(31_000, 30_000).isEmpty(),
                "A same-name replacement inherited the removed world's pending probe or timeout");
        clock.set(40_000);
        old.answer();
        probes.expect(current, 50_000);
        probes.finishPoll();
        require(current.queue.size() == 1 && probes.stalled(55_001, 30_000).containsKey(current),
                "A removed world's reply acknowledged its replacement");
        probes.finishPoll();
        probes.expect(current, 60_000);
        clock.set(80_000);
        current.answer();
        probes.expect(current, 85_000);
        require(current.queue.size() == 1 && probes.stalled(90_001, 30_000).containsKey(current),
                "A stale reply acknowledged a new watch of the same world");
        probes.stop();
        current.answer();
        probes.expect(current, 100_000);
        require(current.queue.isEmpty() && probes.stalled(150_000, 30_000).isEmpty(),
                "A late callback revived a stopped watchdog");
    }

    private static void dumpBatches() {
        AtomicLong snapshots = new AtomicLong();
        var dumps = new WatchdogService.ThreadDumps(() -> {
            snapshots.incrementAndGet();
            return Map.of();
        });
        WatchdogConfig diagnostics = WatchdogConfig.get();
        boolean original = diagnostics.getValue(WatchdogConfig.DUMP_ALL_THREADS);
        try {
            for (boolean all : new boolean[] {false, true}) {
                diagnostics.setValue(WatchdogConfig.DUMP_ALL_THREADS, all);
                snapshots.set(0);
                dumps.beginBatch();
                dumps.dump(false);
                require(snapshots.get() == 0, "A healthy batch captured a stack trace");
                dumps.include("arena");
                dumps.include("survival");
                dumps.dump(false);
                require(snapshots.get() == 1, "Simultaneous stalls did not share a thread snapshot");
                dumps.beginBatch();
                dumps.dump(true);
                dumps.include("arena");
                dumps.dump(false);
                require(snapshots.get() == 2, "A default-world alert duplicated a simultaneous stall dump");
            }
        } finally {
            diagnostics.setValue(WatchdogConfig.DUMP_ALL_THREADS, original);
        }
    }

    private static final class DelayedWorld implements Executor {
        final String name;
        final ArrayDeque<Runnable> queue = new ArrayDeque<>();
        boolean reject;

        DelayedWorld(String name) {
            this.name = name;
        }

        @Override
        public void execute(Runnable task) {
            if (reject) throw new RejectedExecutionException();
            queue.add(task);
        }

        void answer() {
            queue.remove().run();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof DelayedWorld world && name.equals(world.name);
        }

        @Override
        public int hashCode() {
            return name.hashCode();
        }
    }

    private static void neverStartedReplacement() {
        long deferral = 105_000;
        AtomicLong clock = new AtomicLong();
        var watchdog = new WatchdogService.Heartbeats<DelayedWorld>(clock::get);
        DelayedWorld old = new DelayedWorld("default");
        DelayedWorld replacement = new DelayedWorld("default");
        require(watchdog.assess(old, old, false, deferral, 0) == WatchdogService.Verdict.STARTING,
                "A default world that is still starting at boot must not alert");
        require(watchdog.assess(old, old, true, deferral, 1_000) == WatchdogService.Verdict.RUNNING,
                "A started default world must be checked for a heartbeat");
        watchdog.expect(old, 1_000);
        watchdog.expect(old, 6_000);
        require(old.queue.size() == 1, "A delayed default world accumulated probes");
        require(watchdog.assess(old, null, false, deferral, 10_000) == WatchdogService.Verdict.RELOADING,
                "A crashed default world must wait for Hytale's reload");
        require(watchdog.assess(old, replacement, false, deferral, 20_000) == WatchdogService.Verdict.STARTING,
                "A replacement that registered must get the rest of the reload window to start");
        require(watchdog.assess(replacement, replacement, true, deferral, 30_000) == WatchdogService.Verdict.RUNNING,
                "A replacement that started must be checked for a heartbeat");
        watchdog.expect(replacement, 30_000);
        clock.set(31_000);
        old.answer();
        watchdog.expect(replacement, 35_000);
        require(replacement.queue.size() == 1, "The old default world's callback released the new probe");
        require(watchdog.assess(replacement, replacement, false, deferral, 10_000 + deferral + 1)
                        == WatchdogService.Verdict.DOWN,
                "A replacement that registered but never answered on its world thread kept the crash deferral open");
        clock.set(10_000 + deferral + 2);
        replacement.answer();
        require(watchdog.assess(replacement, replacement, false, deferral, 10_000 + deferral + 2)
                        == WatchdogService.Verdict.DOWN,
                "A late callback from the previous watch ended the crash deferral");
        require(watchdog.assess(replacement, replacement, true, deferral, 10_000 + deferral + 3)
                        == WatchdogService.Verdict.RUNNING,
                "A restarted replacement must be checked again");
        watchdog.expect(replacement, 10_000 + deferral + 3);
        clock.set(10_000 + deferral + 4);
        replacement.answer();
        require(watchdog.assess(replacement, null, false, deferral, 400_000) == WatchdogService.Verdict.RELOADING,
                "A later crash must open a new reload window");
        var noReload = new WatchdogService.Heartbeats<DelayedWorld>(clock::get);
        require(noReload.assess(old, null, false, -1, 0) == WatchdogService.Verdict.DOWN,
                "A crash that Hytale does not reload must not defer");
    }

    private static CrashRecoveryConfig crashRecovery(String mode) {
        return CrashRecoveryConfig.CODEC.decode(new BsonDocument("Mode", new BsonString(mode)), new ExtraInfo());
    }
}
