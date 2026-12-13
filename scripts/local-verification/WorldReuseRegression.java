package local.hyinit.verify;

import com.google.gson.JsonObject;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.provider.IndexedStorageChunkStorageProvider;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.VoidWorldGenProvider;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Removes an indexed storage world with DeleteOnRemove while its thread is held after the shutdown hook, so the folder deletion stays
 * deferred, makes a new world with the same name, places a block in it and checks that the folder and the block
 * survive the deferred deletion of the old world.
 */
public final class WorldReuseRegression {
    private static final String WORLD = "refixes-world-reuse";
    private static final String MARKER = "Rock_Stone";
    private static final int X = 3, Y = 100, Z = 5;
    private static final CountDownLatch HOLD = new CountDownLatch(1);
    private static volatile Object held;
    private static volatile Thread heldThread;
    private static final CountDownLatch REACHED = new CountDownLatch(1);

    private WorldReuseRegression() {}

    public static void observeBoot(HytaleServer server) {
        Thread thread = new Thread(() -> run(server), "refixes-world-reuse-check");
        thread.setDaemon(true);
        thread.start();
    }

    public static void shutdownHookReturned(Object thread) {
        if (thread != held) return;
        heldThread = Thread.currentThread();
        REACHED.countDown();
        try {
            HOLD.await(120, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void run(HytaleServer server) {
        String outcome;
        try {
            Universe.get().getUniverseReady().get(180, TimeUnit.SECONDS);
            outcome = check();
        } catch (AssertionError failure) {
            failure.printStackTrace();
            outcome = "fail: " + failure.getMessage();
        } catch (Throwable failure) {
            failure.printStackTrace();
            outcome = "error: " + failure;
        } finally {
            HOLD.countDown();
        }
        try {
            JsonObject result = new JsonObject();
            result.addProperty("worldReuse", outcome);
            Files.writeString(Path.of("world-reuse-result.json"), result.toString());
            JsonObject boot = new JsonObject();
            boot.addProperty("status", "booted");
            Files.writeString(Path.of("boot-result.json"), boot.toString());
            System.out.println("[LocalVerify] World reuse: " + outcome);
        } catch (Throwable failure) {
            failure.printStackTrace();
            server.shutdownServer(ShutdownReason.CRASH);
        }
    }

    private static String check() throws Exception {
        Universe universe = Universe.get();
        Path path = universe.validateWorldPath(WORLD);
        int marker = BlockType.getAssetMap().getIndex(MARKER);
        setup(marker >= 0, MARKER + " is missing from the assets");

        World old = universe.makeWorld(WORLD, path, config(true)).get(120, TimeUnit.SECONDS);
        section(old);
        held = old;
        CompletableFuture<Boolean> removed = universe.removeWorldAsync(WORLD);
        setup(REACHED.await(60, TimeUnit.SECONDS), "the old world did not reach the end of its shutdown hook");
        setup(removed.get(60, TimeUnit.SECONDS), "the old world was not removed");
        setup(universe.getWorld(WORLD) == null, "the old world is still registered");

        CompletableFuture<World> made = universe.makeWorld(WORLD, path, config(false));
        try {
            made.get(5, TimeUnit.SECONDS);
        } catch (TimeoutException waiting) {
        }
        HOLD.countDown();
        World world = made.get(120, TimeUnit.SECONDS);
        try {
            Ref<ChunkStore> section = section(world);
            ChunkStore chunks = world.getChunkStore();
            onWorld(world, () -> BlockOperations.setBlock(chunks, section, X, Y, Z, marker,
                    BlockType.getAssetMap().getAsset(marker), RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER,
                    SetBlockSettings.NONE));
            Thread oldThread = heldThread;
            if (oldThread != null) oldThread.join(TimeUnit.SECONDS.toMillis(60));
            setup(oldThread == null || !oldThread.isAlive(), "the old world thread did not exit");
            Thread.sleep(3000);
            require(Files.isDirectory(path), "the deferred delete of the old world removed the folder of the new one");
        } finally {
            universe.removeWorld(WORLD);
        }

        World reloaded = universe.loadWorld(WORLD).get(120, TimeUnit.SECONDS);
        try {
            Ref<ChunkStore> section = section(reloaded);
            ChunkStore chunks = reloaded.getChunkStore();
            int block = onWorld(reloaded, () ->
                    chunks.getStore().getComponent(section, BlockSection.getComponentType()).get(X, Y, Z));
            require(block == marker, "the block placed in the new world was lost, found "
                    + BlockType.getAssetMap().getAsset(block));
        } finally {
            universe.removeWorld(WORLD);
        }
        return "pass";
    }

    private static WorldConfig config(boolean deleteOnRemove) {
        WorldConfig config = new WorldConfig();
        config.setWorldGenProvider(new VoidWorldGenProvider());
        config.setChunkStorageProvider(new IndexedStorageChunkStorageProvider());
        config.setDeleteOnRemove(deleteOnRemove);
        config.setSpawningNPC(false);
        config.setIsSpawnMarkersEnabled(false);
        config.setDeleteOnUniverseStart(true);
        return config;
    }

    private static Ref<ChunkStore> section(World world) throws Exception {
        ChunkStore chunks = world.getChunkStore();
        chunks.getChunkReferenceAsync(ChunkUtil.indexChunk(0, 0)).get(120, TimeUnit.SECONDS);
        Ref<ChunkStore> section = chunks.getChunkSectionReferenceAtBlockAsync(X, Y, Z).get(120, TimeUnit.SECONDS);
        setup(section != null, "no section at y " + Y);
        return section;
    }

    private static <T> T onWorld(World world, Callable<T> task) throws Exception {
        FutureTask<T> run = new FutureTask<>(task);
        world.execute(run);
        return run.get(30, TimeUnit.SECONDS);
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void setup(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
