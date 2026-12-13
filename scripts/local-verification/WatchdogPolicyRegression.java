package cc.irori.refixes.service;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.config.impl.WatchdogConfig;
import cc.irori.refixes.config.impl.WatchdogRecoveryConfig;
import cc.irori.refixes.listener.CrashRecoveryNotice;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.config.CrashRecoveryConfig;
import com.hypixel.hytale.server.core.universe.world.WorldCrashRecovery;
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
        WatchdogService.StallTracker<String> stalls = new WatchdogService.StallTracker<>();
        stalls.expect("arena", 0);
        stalls.expect("survival", 0);
        stalls.responded("survival", 25_000);
        stalls.expect("arena", 25_000);
        require(stalls.stalled(30_000, 30_000).isEmpty(), "A world reported a stall before ThreadTimeoutMs");
        var stalled = stalls.stalled(30_001, 30_000);
        require(stalled.equals(java.util.Map.of("arena", 30_001L)),
                "A world without a heartbeat for ThreadTimeoutMs must be reported, a responding one not: " + stalled);
        require(stalls.stalled(40_000, 30_000).isEmpty(), "A stalled world must be reported once per ThreadTimeoutMs");
        require(stalls.stalled(60_002, 30_000).containsKey("arena"), "A world that stays stalled must be reported again");
        stalls.responded("arena", 61_000);
        require(!stalls.stalled(80_000, 30_000).containsKey("arena"), "A world that answers again must stop being reported");
        stalls.retain(java.util.Set.of("survival"));
        stalls.responded("arena", 200_000);
        require(!stalls.stalled(500_000, 30_000).containsKey("arena"), "A world no longer watched must not be reported");
    }

    private static void neverStartedReplacement() {
        long deferral = 105_000;
        WatchdogService watchdog = new WatchdogService();
        require(watchdog.assess(true, false, deferral, 0) == WatchdogService.Verdict.STARTING,
                "A default world that is still starting at boot must not alert");
        require(watchdog.assess(true, true, deferral, 1_000) == WatchdogService.Verdict.RUNNING,
                "A started default world must be checked for a heartbeat");
        require(watchdog.assess(false, false, deferral, 10_000) == WatchdogService.Verdict.RELOADING,
                "A crashed default world must wait for Hytale's reload");
        require(watchdog.assess(true, false, deferral, 20_000) == WatchdogService.Verdict.STARTING,
                "A replacement that registered must get the rest of the reload window to start");
        require(watchdog.assess(true, true, deferral, 30_000) == WatchdogService.Verdict.RUNNING,
                "A replacement that started must be checked for a heartbeat");
        require(watchdog.assess(true, false, deferral, 10_000 + deferral + 1) == WatchdogService.Verdict.DOWN,
                "A replacement that registered but never answered on its world thread kept the crash deferral open");
        watchdog.responded(10_000 + deferral + 2);
        require(watchdog.assess(true, true, deferral, 10_000 + deferral + 3) == WatchdogService.Verdict.RUNNING,
                "A heartbeat from the world thread must end the crash deferral");
        require(watchdog.assess(false, false, deferral, 400_000) == WatchdogService.Verdict.RELOADING,
                "A later crash must open a new reload window");
        WatchdogService noReload = new WatchdogService();
        require(noReload.assess(false, false, -1, 0) == WatchdogService.Verdict.DOWN,
                "A crash that Hytale does not reload must not defer");
    }

    private static CrashRecoveryConfig crashRecovery(String mode) {
        return CrashRecoveryConfig.CODEC.decode(new BsonDocument("Mode", new BsonString(mode)), new ExtraInfo());
    }
}
