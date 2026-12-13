package local.hyinit.verify;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.universe.world.storage.IChunkLoader;
import com.hypixel.hytale.server.core.universe.world.worldgen.IWorldGen;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class RetainedColumnReloadRegression {
    private static final String WORLD = "refixes-retained-column-reload";
    private static final int X = 40, Z = 40;
    private static final long WAIT_SECONDS = 120;

    private RetainedColumnReloadRegression() {}

    public static String run() throws Exception {
        if (!cc.irori.refixes.early.EarlyOptions.isMixinEnabled("MixinReadOnlySectionUnload")
                && cc.irori.refixes.version.HytaleVersions.running().startsWith("0.8.")) {
            System.out.println("[LocalVerify] Retained column reload regression SKIPPED, ReadOnlyChunkUnload is off");
            return "skipped";
        }
        WorldConfig config = new WorldConfig();
        config.setCanSaveChunks(false);
        World world = Universe.get()
                .makeWorld(WORLD, Universe.get().validateWorldPath(WORLD), config)
                .get(120, TimeUnit.SECONDS);
        try {
            ChunkStore chunks = world.getChunkStore();
            long index = ChunkUtil.indexChunk(X, Z);
            chunks.getChunkReferenceAsync(index, GetChunkFlags.NONE).get(120, TimeUnit.SECONDS);
            setup(chunks.getLoader() instanceof IChunkLoader.Cubic, "the world's chunk loader is not cubic");
            setup(!(chunks.getGenerator() instanceof IWorldGen.Cubic), "the stock world generator is cubic");
            onThread(world, () -> {
                Ref<ChunkStore> column = chunks.getChunkReference(index);
                setup(column != null && column.isValid(), "the column must be loaded");
                chunks.getStore().getComponent(column, WorldChunk.getComponentType()).addKeepLoaded();
                return null;
            });
            int[][] generated = new int[ChunkUtil.HEIGHT_SECTIONS][];
            int solid = 0;
            for (int y = 0; y < ChunkUtil.HEIGHT_SECTIONS; y++) {
                generated[y] = blocks(world, chunks, chunks.getChunkSectionReferenceAsync(X, y, Z).get(120, TimeUnit.SECONDS));
                for (int block : generated[y]) if (block != 0) solid++;
            }
            setup(solid > 0, "the generated column has no blocks");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            while (true) {
                int resident = onThread(world, () -> {
                    setup(chunks.getChunkReference(index) != null, "the kept column unloaded");
                    int count = 0;
                    for (int y = 0; y < ChunkUtil.HEIGHT_SECTIONS; y++) {
                        if (chunks.getChunkSectionReference(X, y, Z) != null) count++;
                    }
                    return count;
                });
                if (resident == 0) break;
                if (System.nanoTime() > deadline) {
                    throw new AssertionError(resident + " sections of a column in a world that saves no chunks did not"
                            + " unload within " + WAIT_SECONDS + "s");
                }
                Thread.sleep(500);
            }
            StringBuilder lost = new StringBuilder();
            for (int y = 0; y < ChunkUtil.HEIGHT_SECTIONS; y++) {
                int[] reloaded = blocks(world, chunks, chunks.getChunkSectionReferenceAsync(X, y, Z).get(120, TimeUnit.SECONDS));
                int differ = 0;
                for (int i = 0; i < reloaded.length; i++) if (reloaded[i] != generated[y][i]) differ++;
                if (differ > 0) lost.append(" section ").append(y).append(": ").append(differ).append(" blocks");
            }
            require(lost.isEmpty(), "sections reloaded into a retained column lost their generated terrain:" + lost);
        } finally {
            Universe.get().removeWorld(WORLD);
        }
        System.out.println("[LocalVerify] Retained column reload regression PASS");
        return "generated terrain kept across section unload and reload";
    }

    private static int[] blocks(World world, ChunkStore chunks, Ref<ChunkStore> section) throws Exception {
        if (section == null) return new int[ChunkUtil.SIZE_BLOCKS];
        return onThread(world, () -> {
            BlockSection blocks = chunks.getStore().getComponent(section, BlockSection.getComponentType());
            int[] copy = new int[ChunkUtil.SIZE_BLOCKS];
            if (blocks != null) for (int i = 0; i < copy.length; i++) copy[i] = blocks.get(i);
            return copy;
        });
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void setup(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static <T> T onThread(World world, Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        world.execute(task);
        return task.get(30, TimeUnit.SECONDS);
    }
}
