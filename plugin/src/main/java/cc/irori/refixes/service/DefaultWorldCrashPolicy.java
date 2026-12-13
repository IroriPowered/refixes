package cc.irori.refixes.service;

import com.hypixel.hytale.server.core.config.CrashRecoveryConfig;
import com.hypixel.hytale.server.core.universe.world.WorldCrashRecovery;
import javax.annotation.Nullable;

public final class DefaultWorldCrashPolicy {

    private DefaultWorldCrashPolicy() {}

    static WorldCrashRecovery resolve(
            @Nullable CrashRecoveryConfig perWorld,
            @Nullable WorldCrashRecovery serverMode,
            boolean singleplayer,
            boolean deleteOnRemove) {
        WorldCrashRecovery mode = perWorld != null ? perWorld.getMode() : null;
        if (mode == null) mode = serverMode;
        if (mode == null) mode = singleplayer ? WorldCrashRecovery.None : WorldCrashRecovery.Reload;
        return mode == WorldCrashRecovery.Reload && deleteOnRemove ? WorldCrashRecovery.None : mode;
    }

    public static WorldCrashRecovery resolve(
            @Nullable CrashRecoveryConfig perWorld,
            boolean defaultWorld,
            CrashRecoveryConfig server,
            boolean singleplayer,
            boolean deleteOnRemove) {
        if (defaultWorld) return resolve(perWorld, server.getMode(), singleplayer, deleteOnRemove);
        if (perWorld == null) return WorldCrashRecovery.None;
        WorldCrashRecovery mode = perWorld.getMode() != null ? perWorld.getMode() : WorldCrashRecovery.Reload;
        return mode == WorldCrashRecovery.Reload && deleteOnRemove ? WorldCrashRecovery.None : mode;
    }

    public static WorldCrashRecovery fallback(
            @Nullable CrashRecoveryConfig perWorld, boolean defaultWorld, CrashRecoveryConfig server) {
        if (perWorld != null) return perWorld.getFallback();
        return defaultWorld ? server.getFallback() : WorldCrashRecovery.None;
    }

    static long deferralMillis(
            @Nullable CrashRecoveryConfig perWorld,
            CrashRecoveryConfig server,
            boolean singleplayer,
            boolean deleteOnRemove,
            long threadTimeoutMs) {
        if (resolve(perWorld, server.getMode(), singleplayer, deleteOnRemove) != WorldCrashRecovery.Reload) return -1;
        CrashRecoveryConfig numbers = perWorld != null ? perWorld : server;
        return numbers.getMaxAttempts() * (numbers.getRetryDelaySeconds() * 1000L + threadTimeoutMs);
    }
}
