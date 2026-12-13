package local.hyinit.verify;

import com.google.gson.JsonObject;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.component.ChunkSavingSystems;
import com.hypixel.hytale.server.core.universe.world.storage.provider.RocksDbChunkStorageProvider;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

public final class SaveConcurrencyRegression {
    private static final String WORLD = "refixes-save-concurrency";
    private static final int COLUMNS = 4;
    private static final int LAYERS = 8;

    private SaveConcurrencyRegression() {}

    public static void observeBoot(HytaleServer server) {
        String outcome;
        try {
            check();
            outcome = "pass";
        } catch (AssertionError failure) {
            failure.printStackTrace();
            outcome = "fail: " + failure.getMessage();
        } catch (Throwable failure) {
            failure.printStackTrace();
            outcome = "error: " + failure;
        }
        try {
            JsonObject result = new JsonObject();
            result.addProperty("saveConcurrency", outcome);
            Files.writeString(Path.of("save-concurrency-result.json"), result.toString());
            JsonObject boot = new JsonObject();
            boot.addProperty("status", "booted");
            Files.writeString(Path.of("boot-result.json"), boot.toString());
            System.out.println("[LocalVerify] Save concurrency: " + outcome);
        } catch (Throwable failure) {
            failure.printStackTrace();
            server.shutdownServer(ShutdownReason.CRASH);
        }
    }

    private static void check() throws Exception {
        World world = Universe.get().addWorld(WORLD, "Void", "RocksDb").get(60, TimeUnit.SECONDS);
        CountDownLatch disk = new CountDownLatch(1);
        try {
            world.getWorldConfig().setCanUnloadChunks(false);
            ChunkStore chunks = world.getChunkStore();
            List<Ref<ChunkStore>> sections = new ArrayList<>();
            for (int cx = 0; cx < COLUMNS; cx++) {
                for (int cz = 0; cz < COLUMNS; cz++) {
                    chunks.getChunkReferenceAsync(ChunkUtil.indexChunk(cx, cz)).get(120, TimeUnit.SECONDS);
                    for (int cy = 0; cy < LAYERS; cy++) {
                        Ref<ChunkStore> section = chunks.getChunkSectionReferenceAsync(cx, cy, cz).get(120, TimeUnit.SECONDS);
                        setup(section != null, "the void world has no section at " + cx + ", " + cy + ", " + cz);
                        sections.add(section);
                    }
                }
            }
            setup(await(world, chunks, sections, s -> !s.needsSaving() && !s.isSaving()) == sections.size(),
                    "the new sections did not finish their first save");
            Thread.sleep(6000);

            Field db = RocksDbChunkStorageProvider.Saver.class.getDeclaredField("db");
            db.setAccessible(true);
            ThreadPoolExecutor io = (ThreadPoolExecutor) ((RocksDbChunkStorageProvider.RocksDbResource) db.get(chunks.getSaver())).ioExecutor;
            int threads = io.getCorePoolSize();
            CountDownLatch busy = new CountDownLatch(threads);
            for (int i = 0; i < threads; i++) {
                io.execute(() -> {
                    busy.countDown();
                    try {
                        disk.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            setup(busy.await(30, TimeUnit.SECONDS), "the chunk storage threads did not all start the blocking task");

            onWorld(world, () -> {
                for (Ref<ChunkStore> ref : sections) chunks.getStore().getComponent(ref, ChunkSection.getComponentType()).markNeedsSaving();
                return null;
            });
            long until = world.getTick() + 15;
            while (world.getTick() < until) Thread.sleep(10);
            int started = count(world, chunks, sections, ChunkSection::isSaving);
            disk.countDown();
            int drained = await(world, chunks, sections, s -> !s.needsSaving() && !s.isSaving());
            require(drained == sections.size(), (sections.size() - drained) + " of " + sections.size()
                    + " dirty sections were still unsaved 60 seconds after the disk was free again");
            int vanilla = ChunkSavingSystems.Data.DEFAULT_MAX_IN_FLIGHT_SAVES;
            require(started > vanilla, started + " of " + sections.size() + " dirty sections started to save while the"
                    + " disk was busy, no more than Hytale's limit of " + vanilla + " saves at once, so a flight over new"
                    + " terrain outruns the section saves");

            int stone = BlockType.getAssetMap().getIndex("Rock_Stone");
            Ref<ChunkStore> first = sections.getFirst();
            onWorld(world, () -> {
                var blocks = chunks.getStore().getComponent(first, BlockSection.getComponentType());
                setup(blocks.set(0, stone, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER), "no direct block change");
                return null;
            });
            long changed = System.nanoTime();
            require(await(world, chunks, List.of(first), s -> !s.needsSaving() && !s.isSaving()) == 1,
                    "a direct block change right after a save was still unsaved 60 seconds later");
            long savedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - changed);
            require(savedMs < 3000, "a direct block change right after a save took " + savedMs
                    + " ms to save, so a crash in that window loses it");

            onWorld(world, () -> {
                for (Ref<ChunkStore> ref : sections) chunks.getStore().getComponent(ref, ChunkSection.getComponentType()).markNeedsSaving();
                var blocks = chunks.getStore().getComponent(first, BlockSection.getComponentType());
                setup(blocks.set(1, stone, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER), "no second direct block change");
                return null;
            });
            long resaveUntil = world.getTick() + 15;
            while (world.getTick() < resaveUntil) Thread.sleep(10);
            int waiting = count(world, chunks, sections, s -> s.needsSaving() && !s.isSaving());
            require(waiting == 0, waiting + " sections still waiting 15 ticks after a new change;"
                    + " Hytale's own dirty marks must bypass the resave interval");
            int later = await(world, chunks, sections, s -> !s.needsSaving() && !s.isSaving());
            require(later == sections.size(), (sections.size() - later) + " of " + sections.size()
                    + " sections changed right after a save were still unsaved 60 seconds later");
        } finally {
            disk.countDown();
            Universe.get().removeWorld(WORLD);
        }
    }

    private static int await(World world, ChunkStore chunks, List<Ref<ChunkStore>> sections, Predicate<ChunkSection> done)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        int count;
        while ((count = count(world, chunks, sections, done)) < sections.size() && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        return count;
    }

    private static int count(World world, ChunkStore chunks, List<Ref<ChunkStore>> sections, Predicate<ChunkSection> test)
            throws Exception {
        return onWorld(world, () -> {
            int n = 0;
            for (Ref<ChunkStore> ref : sections) {
                if (test.test(chunks.getStore().getComponent(ref, ChunkSection.getComponentType()))) n++;
            }
            return n;
        });
    }

    private static <T> T onWorld(World world, java.util.concurrent.Callable<T> task) throws Exception {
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
