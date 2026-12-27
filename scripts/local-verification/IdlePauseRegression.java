package local.hyinit.verify;

import com.google.gson.JsonObject;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.builtin.instances.removal.TimeoutCondition;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.VoidWorldGenProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

public final class IdlePauseRegression {
    private static final String IDLE = "refixes-idle-ordinary";
    private static final String TIMED = "refixes-idle-timed";
    private static final String LATE = "refixes-idle-late";
    private static final double TIMEOUT_SECONDS = 15;
    private static final int WAIT_SECONDS = 60;

    private IdlePauseRegression() {}

    public static void observeBoot(HytaleServer server) {
        Thread thread = new Thread(() -> run(server), "refixes-idle-pause-check");
        thread.setDaemon(true);
        thread.start();
    }

    private static void run(HytaleServer server) {
        JsonObject result = new JsonObject();
        try {
            Universe.get().getUniverseReady().get(180, TimeUnit.SECONDS);
            check(result);
        } catch (Throwable failure) {
            failure.printStackTrace();
            result.addProperty("error", failure.toString());
        }
        try {
            Files.writeString(Path.of("idle-pause-result.json"), result.toString());
            JsonObject boot = new JsonObject();
            boot.addProperty("status", "booted");
            Files.writeString(Path.of("boot-result.json"), boot.toString());
            System.out.println("[LocalVerify] Idle pause: " + result);
        } catch (Throwable failure) {
            failure.printStackTrace();
            server.shutdownServer(ShutdownReason.CRASH);
        }
    }

    private static void check(JsonObject result) throws Exception {
        World idle = make(IDLE, new WorldConfig());
        WorldConfig lateConfig = new WorldConfig();
        InstanceWorldConfig lateInstance = InstanceWorldConfig.ensureAndGet(lateConfig);
        World late = make(LATE, lateConfig);
        boolean paused = await(() -> idle.isPaused() && late.isPaused());
        result.addProperty("ordinaryPaused", paused ? "pass" : "fail: idle worlds without removal conditions not paused");

        WorldConfig timedConfig = new WorldConfig();
        InstanceWorldConfig.ensureAndGet(timedConfig).setRemovalConditions(new TimeoutCondition(TIMEOUT_SECONDS));
        World timed = make(TIMED, timedConfig);
        late.execute(() -> lateInstance.setRemovalConditions(new TimeoutCondition(TIMEOUT_SECONDS)));

        result.addProperty("instanceRemoved", removal(timed));
        result.addProperty("lateConditionRemoved", removal(late));
        result.addProperty("ordinaryKept", Universe.get().getWorld(IDLE) == idle && idle.isPaused()
                ? "pass" : "fail: ordinary idle world removed or resumed");
    }

    private static String removal(World world) throws Exception {
        if (await(() -> Universe.get().getWorld(world.getName()) != world)) return "pass";
        return "fail: still loaded " + WAIT_SECONDS + " s after a " + (int) TIMEOUT_SECONDS + " s timeout, paused="
                + world.isPaused();
    }

    private static World make(String name, WorldConfig config) throws Exception {
        config.setWorldGenProvider(new VoidWorldGenProvider());
        config.setSpawningNPC(false);
        config.setIsSpawnMarkersEnabled(false);
        config.setDeleteOnRemove(true);
        config.setDeleteOnUniverseStart(true);
        Universe universe = Universe.get();
        return universe.makeWorld(name, universe.validateWorldPath(name), config).get(120, TimeUnit.SECONDS);
    }

    private static boolean await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() - deadline >= 0) return false;
            Thread.sleep(100);
        }
        return true;
    }
}
