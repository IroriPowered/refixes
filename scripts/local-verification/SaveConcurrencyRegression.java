package local.hyinit.verify;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.duck.SaveInterval;
import cc.irori.refixes.early.util.RandomTickScope;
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
import com.hypixel.hytale.server.core.universe.world.storage.component.SectionSavingSystem;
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
    private static final long SAVE_WINDOW = TimeUnit.SECONDS.toNanos(3);

    private SaveConcurrencyRegression() {}

    public static void observeBoot(HytaleServer server) {
        String outcome;
        try {
            String phase = System.getProperty("local.verify.sectionSafety");
            if (phase == null) check();
            else SectionSafetyRegression.check(phase);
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
            if (outcome.equals("pass") && Boolean.getBoolean("local.verify.killAfterReadback")) {
                Files.createFile(Path.of("readback-complete"));
                return;
            }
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
            var loader = (RocksDbChunkStorageProvider.Loader) chunks.getLoader();
            verifyDirectSave(world, chunks, first, loader, stone);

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
            BlockSection stored = readBack(loader);
            require(stored.get(0) == stone && stored.get(1) == stone,
                    "the normal resave did not preserve both block changes in RocksDB");
            verifyBackgroundSave(world, chunks, first, loader, stone);
        } finally {
            disk.countDown();
            Universe.get().removeWorld(WORLD);
        }
    }

    private static void verifyDirectSave(World world, ChunkStore chunks, Ref<ChunkStore> first,
            RocksDbChunkStorageProvider.Loader loader, int stone) throws Exception {
        boolean blockChangeSaving = EarlyOptions.isMixinEnabled("MixinBlockSectionSaveMarks");
        setup(Boolean.toString(blockChangeSaving).equals(System.getProperty("local.verify.blockChangeSaving")),
                "BlockChangeSaving did not match the requested mode");
        setup(stone > BlockType.UNKNOWN_ID, "Rock_Stone is missing");

        onWorld(world, () -> {
            chunks.getStore().getComponent(first, ChunkSection.getComponentType()).markNeedsSaving();
            return null;
        });
        setup(await(world, chunks, List.of(first), s -> !s.needsSaving() && !s.isSaving()) == 1,
                "the baseline save did not finish");
        BlockSection baseline = readBack(loader);
        setup(baseline.get(0) == BlockType.EMPTY_ID && baseline.get(1) == BlockType.EMPTY_ID,
                "expected two persisted air blocks before the direct changes");

        long changed = onWorld(world, () -> {
            var section = chunks.getStore().getComponent(first, ChunkSection.getComponentType());
            var blocks = chunks.getStore().getComponent(first, BlockSection.getComponentType());
            var lighting = world.getChunkLighting();
            setup(!section.needsSaving() && !section.isSaving() && blocks.hasLocalLight()
                            && !lighting.isQueued(chunks, 0, 0, 0),
                    "the section was not clean and idle before the direct change");
            long start = System.nanoTime();
            setup(((SaveInterval) section).refixes$savedRecently(blockChangeSaving ? start : start + SAVE_WINDOW),
                    "the baseline interval was too short to distinguish an immediate save");
            setup(blocks.set(0, stone, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER), "no direct block change");
            if (blockChangeSaving) {
                require(section.needsSaving(), "the raw block change did not mark its section");
                require(!((SaveInterval) section).refixes$savedRecently(start),
                        "the raw block change was deferred like a random tick");
            } else {
                setup(!section.needsSaving() && !section.isSaving(), "the negative control was already marked");
                require(blocks.get(0) == stone && readBack(loader).get(0) == BlockType.EMPTY_ID,
                        "the no-write control did not distinguish live stone from persisted air");
                setup(!blocks.hasLocalLight() && !lighting.isQueued(chunks, 0, 0, 0),
                        "the direct change did not leave local light invalid and idle");
                lighting.addToQueue(chunks, 0, 0, 0);
            }
            return start;
        });

        String path = blockChangeSaving ? "raw block change" : "explicit local relight";
        int persisted = readBack(loader).get(0);
        while (persisted != stone && System.nanoTime() - changed < SAVE_WINDOW) {
            Thread.sleep(25);
            persisted = readBack(loader).get(0);
        }
        long elapsed = System.nanoTime() - changed;
        require(persisted == stone && elapsed < SAVE_WINDOW,
                path + " did not persist Rock_Stone in RocksDB within 3 seconds (expected " + stone + ", read " + persisted + ")");
        if (!blockChangeSaving) {
            require(onWorld(world, () -> chunks.getStore().getComponent(first, BlockSection.getComponentType()).hasLocalLight()),
                    "the requested local relight did not restore valid light");
        }
        System.out.println("[LocalVerify] RocksDB readback after " + path + ": " + TimeUnit.NANOSECONDS.toMillis(elapsed) + " ms");
    }

    private static void verifyBackgroundSave(World world, ChunkStore chunks, Ref<ChunkStore> first,
            RocksDbChunkStorageProvider.Loader loader, int stone) throws Exception {
        boolean randomTick = EarlyOptions.isMixinEnabled("MixinBlockSectionSaveMarks");
        require(EarlyOptions.isMixinEnabled("MixinRandomTickSaveScope") == randomTick,
                "the random tick save scope did not follow BlockChangeSaving");
        int seconds = Integer.getInteger("local.verify.backgroundSaveWaitSeconds", 5);
        require(EarlyOptions.BACKGROUND_SAVE_WAIT_SECONDS.get() == seconds,
                "expected BackgroundSaveWaitSeconds=" + seconds);
        long interval = TimeUnit.SECONDS.toNanos(seconds);

        long earliest = onWorld(world, () -> {
            var store = chunks.getStore();
            var section = store.getComponent(first, ChunkSection.getComponentType());
            setup(!section.isSaving() && !section.needsSaving(), "background baseline was not idle");
            section.markNeedsSaving();
            long before = System.nanoTime();
            new SectionSavingSystem().tick(0, 0, store);
            long after = System.nanoTime();
            setup(section.isSaving() && !section.needsSaving(), "background baseline did not start");
            var clock = (SaveInterval) section;
            require(clock.refixes$savedRecently(before + interval - 1)
                            && !clock.refixes$savedRecently(after + interval),
                    "background interval does not match the configured " + seconds + " seconds");
            return before + interval;
        });
        setup(await(world, chunks, List.of(first), s -> !s.needsSaving() && !s.isSaving()) == 1,
                "background baseline did not finish");
        setup(readBack(loader).get(2) == BlockType.EMPTY_ID, "expected persisted air before the background edit");

        long changedTick = onWorld(world, () -> {
            var store = chunks.getStore();
            var section = store.getComponent(first, ChunkSection.getComponentType());
            var blocks = store.getComponent(first, BlockSection.getComponentType());
            setup(!section.needsSaving() && !section.isSaving() && System.nanoTime() < earliest,
                    "background baseline did not leave an idle section inside the interval");
            if (randomTick) {
                int[] depth = RandomTickScope.enter();
                try {
                    setup(blocks.set(2, stone, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER),
                            "no random tick block change");
                } finally {
                    RandomTickScope.exit(depth);
                }
            } else {
                setup(blocks.set(2, stone, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER),
                        "no background block change");
                require(!section.needsSaving(), "BlockChangeSaving marked an edit while disabled");
                ((SaveInterval) section).refixes$markBackgroundChange();
            }
            require(section.needsSaving() && !section.isSaving(), "background edit was not marked dirty");
            return world.getTick();
        });

        boolean sawPending = false;
        while (System.nanoTime() < earliest) {
            boolean checkDisk = !sawPending;
            boolean pending = onWorld(world, () -> {
                var store = chunks.getStore();
                var section = store.getComponent(first, ChunkSection.getComponentType());
                if (System.nanoTime() >= earliest || world.getTick() < changedTick + 3) return false;
                require(section.needsSaving() && !section.isSaving(),
                        "a native save tick consumed the background edit before the interval expired");
                require(store.getResource(ChunkStore.SAVE_RESOURCE).getDirtySectionsBacklog() > 0,
                        "the native dirty scan lost the deferred section from the backlog");
                if (checkDisk) {
                    require(readBack(loader).get(2) == BlockType.EMPTY_ID,
                            "the background edit reached RocksDB before the interval expired");
                }
                return true;
            });
            sawPending |= pending;
            Thread.sleep(25);
        }
        setup(sawPending, "no native save ticks observed inside the background interval");
        require(await(world, chunks, List.of(first), s -> !s.needsSaving() && !s.isSaving()) == 1,
                "background edit stayed dirty after the interval expired");
        var stored = readBack(loader);
        require(stored.get(0) == stone && stored.get(1) == stone && stored.get(2) == stone,
                "the deferred save did not preserve all three block changes in RocksDB");
        System.out.println("[LocalVerify] " + (randomTick ? "Random tick" : "Background mark")
                + " remained dirty across save ticks, then reached RocksDB (wait " + seconds + " s)");
    }

    private static BlockSection readBack(RocksDbChunkStorageProvider.Loader loader) throws Exception {
        var holder = loader.loadSectionHolder(0, 0, 0).get(SAVE_WINDOW, TimeUnit.NANOSECONDS);
        setup(holder != null, "missing RocksDB section (0,0,0)");
        var blocks = holder.getComponent(BlockSection.getComponentType());
        setup(blocks != null, "missing block data in RocksDB section (0,0,0)");
        return blocks;
    }

    static int await(World world, ChunkStore chunks, List<Ref<ChunkStore>> sections, Predicate<ChunkSection> done)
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

    static <T> T onWorld(World world, java.util.concurrent.Callable<T> task) throws Exception {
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
