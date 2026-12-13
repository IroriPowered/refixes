package local.hyinit.verify;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class ReadOnlyUnloadRegression {
    private static final String WORLD = "refixes-read-only-unload";
    private static final int X = 40, Z = 40;
    private static final long WAIT_SECONDS = 60;

    private ReadOnlyUnloadRegression() {}

    public static String run() throws Exception {
        if (!cc.irori.refixes.early.EarlyOptions.isMixinEnabled("MixinReadOnlySectionUnload")
                && cc.irori.refixes.version.HytaleVersions.running().startsWith("0.8.")) {
            System.out.println("[LocalVerify] Read-only world unload regression SKIPPED, ReadOnlyChunkUnload is off");
            return "skipped";
        }
        World world = Universe.get().addWorld(WORLD, "Flat", "Empty").get(60, TimeUnit.SECONDS);
        try {
            onThread(world, () -> {
                world.getWorldConfig().setCanSaveChunks(false);
                return null;
            });
            ChunkStore chunks = world.getChunkStore();
            long index = ChunkUtil.indexChunk(X, Z);
            chunks.getChunkReferenceAsync(index, GetChunkFlags.NONE).get(120, TimeUnit.SECONDS);
            Ref<ChunkStore> sectionRef =
                    chunks.getChunkSectionReferenceAsync(X, 4, Z).get(120, TimeUnit.SECONDS);
            onThread(world, () -> {
                Ref<ChunkStore> column = chunks.getChunkReference(index);
                require(column != null && column.isValid(), "the column must be loaded");
                chunks.getStore().getComponent(column, WorldChunk.getComponentType()).markNeedsSaving();
                chunks.getStore().getComponent(sectionRef, ChunkSection.getComponentType()).markNeedsSaving();
                return null;
            });
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            String state;
            while (true) {
                state = onThread(world, () -> {
                    boolean column = chunks.getChunkReference(index) != null;
                    boolean section = chunks.getChunkSectionReference(X, 4, Z) != null;
                    return column || section ? "column loaded " + column + ", section loaded " + section : null;
                });
                if (state == null) break;
                if (System.nanoTime() > deadline) {
                    throw new AssertionError("a dirty column and section of a world that saves no chunks did not unload"
                            + " within " + WAIT_SECONDS + "s: " + state);
                }
                Thread.sleep(500);
            }
        } finally {
            Universe.get().removeWorld(WORLD);
        }
        System.out.println("[LocalVerify] Read-only world unload regression PASS");
        return "dirty column and section unloaded";
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static <T> T onThread(World world, Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        world.execute(task);
        return task.get(30, TimeUnit.SECONDS);
    }
}
