package local.hyinit.verify;

import static local.hyinit.verify.SaveConcurrencyRegression.await;
import static local.hyinit.verify.SaveConcurrencyRegression.onWorld;
import static local.hyinit.verify.SaveConcurrencyRegression.require;
import static local.hyinit.verify.SaveConcurrencyRegression.setup;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.util.SectionScratch;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.asset.type.environment.config.Environment;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.EnvironmentSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.component.SectionSavingSystem;
import com.hypixel.hytale.server.core.universe.world.storage.provider.RocksDbChunkStorageProvider;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class SectionSafetyRegression {
    private static final String WORLD = "refixes-section-safety";

    static void check(String phase) throws Exception {
        boolean write = phase.equals("write");
        setup(EarlyOptions.isMixinEnabled("MixinSectionSerializationScope") == write
                && EarlyOptions.isMixinEnabled("MixinBlockSectionTickScratch") == write, "wrong scratch arm");
        int stone = BlockType.getAssetMap().getIndex("Rock_Stone");
        var assets = Environment.getAssetMap();
        int[] ids = assets.getAssetMap().keySet().stream().sorted().mapToInt(assets::getIndex)
                .filter(id -> id > Environment.UNKNOWN_ID).distinct().limit(2).toArray();
        setup(stone > BlockType.UNKNOWN_ID && ids.length == 2, "missing block or environment assets");
        if (phase.equals("reopen")) {
            var universe = Universe.get();
            World world = universe.getWorld(WORLD);
            if (world == null) world = universe.loadWorld(WORLD).get(60, TimeUnit.SECONDS);
            readBack(world.getChunkStore(), stone, ids);
            return;
        }
        fixtures(stone, ids);
        if (phase.equals("reference")) return;
        setup(write, "unknown section safety phase");
        World world = Universe.get().addWorld(WORLD, "Void", "RocksDb").get(60, TimeUnit.SECONDS);
        world.getWorldConfig().setCanUnloadChunks(false);
        var chunks = world.getChunkStore();
        chunks.getChunkReferenceAsync(ChunkUtil.indexChunk(0, 0)).get(60, TimeUnit.SECONDS);
        var first = chunks.getChunkSectionReferenceAsync(0, 0, 0).get(60, TimeUnit.SECONDS);
        var second = chunks.getChunkSectionReferenceAsync(0, 1, 0).get(60, TimeUnit.SECONDS);
        var refs = List.of(first, second);
        idle(world, chunks, refs);
        orderedWrites(world, chunks, refs, stone, ids);
        idle(world, chunks, refs);
        readBack(chunks, stone, ids);
    }

    private static void fixtures(int stone, int[] ids) throws Exception {
        var info = ExtraInfo.THREAD_LOCAL.get();
        var blocks = new BlockSection();
        var environment = new EnvironmentSection(ids[0]);
        var waiting = BlockSection.class.getDeclaredField("tickingWaitAdjacentBlocks");
        waiting.setAccessible(true);
        var adjacent = (BitSet) waiting.get(blocks);
        try (var out = new DataOutputStream(Files.newOutputStream(Path.of("section-fixtures.bin")))) {
            record(out, blocks.serialize(info));
            record(out, environment.serialize(info));
            blocks.set(0, stone, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER);
            blocks.setTicking(64, true);
            blocks.setTicking(32767, true);
            adjacent.set(63);
            adjacent.set(64);
            environment.setRange(31, 31, 1, 30, ids[1]);
            var snapshot = (EnvironmentSection) environment.clone();
            byte[] oldEnvironment = environment.serialize(info);
            byte[] oldBlocks = blocks.serialize(info);
            byte[] immutable = oldBlocks.clone();
            record(out, oldBlocks);
            record(out, oldEnvironment);
            require(!blocks.isTicking(63), "serialization mutated the live ticking bits");
            adjacent.clear();
            blocks.setTicking(32767, false);
            blocks.setTicking(64, false);
            record(out, blocks.serialize(info));
            require(Arrays.equals(immutable, oldBlocks), "later save aliased an old block result");
            for (int i = 0; i < 32; i++) environment.setRange(i, 0, 0, i, ids[1]);
            record(out, environment.serialize(info));
            require(Arrays.equals(oldEnvironment, snapshot.serialize(info)), "clone lost its immutable environment state");
            var scope = SectionScratch.enter();
            try {
                char[] table = SectionScratch.table(2048);
                Arrays.fill(table, (char) 1);
                require(Arrays.equals(oldEnvironment, snapshot.serialize(info)), "nested serialization changed the payload");
                require(table[0] == 1, "nested serialization cleared its parent's table");
            } finally {
                scope.exit();
            }
            record(out, snapshot.serialize(info));
            environment.setUniform(ids[1]);
            record(out, environment.serialize(info));
        }
    }

    private static void record(DataOutputStream out, byte[] bytes) throws Exception {
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static void idle(World world, ChunkStore chunks, List<Ref<ChunkStore>> refs) throws Exception {
        setup(await(world, chunks, refs, s -> !s.needsSaving() && !s.isSaving()) == refs.size(), "section saves stalled");
    }

    private static void orderedWrites(World world, ChunkStore chunks, List<Ref<ChunkStore>> refs, int stone, int[] ids)
            throws Exception {
        var field = RocksDbChunkStorageProvider.Saver.class.getDeclaredField("db");
        field.setAccessible(true);
        var db = (RocksDbChunkStorageProvider.RocksDbResource) field.get(chunks.getSaver());
        var io = (ThreadPoolExecutor) db.ioExecutor;
        var blocked = new CountDownLatch(io.getCorePoolSize());
        var release = new CountDownLatch(1);
        try {
            for (int i = 0; i < io.getCorePoolSize(); i++) {
                io.execute(() -> {
                    blocked.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            setup(blocked.await(30, TimeUnit.SECONDS), "failed to isolate the first write");
            onWorld(world, () -> {
                var store = chunks.getStore();
                for (int i = 0; i < refs.size(); i++) {
                    var ref = refs.get(i);
                    var environment = store.ensureAndGetComponent(ref, EnvironmentSection.getComponentType());
                    environment.setUniform(ids[i]);
                    environment.set(2, 1, 0, ids[1 - i]);
                    var blocks = store.getComponent(ref, BlockSection.getComponentType());
                    blocks.set(i, stone, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER);
                    store.getComponent(ref, ChunkSection.getComponentType()).markNeedsSaving();
                }
                new SectionSavingSystem().tick(0, 0, store);
                for (var ref : refs) {
                    var section = store.getComponent(ref, ChunkSection.getComponentType());
                    setup(section.isSaving() && !section.needsSaving(), "first snapshot not in flight");
                }
                var first = refs.getFirst();
                var environment = store.getComponent(first, EnvironmentSection.getComponentType());
                environment.setRange(2, 0, 1, 31, ids[1]);
                store.getComponent(first, BlockSection.getComponentType()).set(3, stone, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER);
                var section = store.getComponent(first, ChunkSection.getComponentType());
                section.markNeedsSaving();
                new SectionSavingSystem().tick(0, 0, store);
                require(section.isSaving() && section.needsSaving(), "newer edit consumed before the older save finished");
                return null;
            });
        } finally {
            release.countDown();
        }
    }

    private static void readBack(ChunkStore chunks, int stone, int[] ids) throws Exception {
        var loader = (RocksDbChunkStorageProvider.Loader) chunks.getLoader();
        for (int y = 0; y < 2; y++) {
            var holder = loader.loadSectionHolder(0, y, 0).get(30, TimeUnit.SECONDS);
            require(holder != null, "missing persisted section " + y);
            var blocks = holder.getComponent(BlockSection.getComponentType());
            require(blocks != null && blocks.get(y) == stone && blocks.get(1 - y) == BlockType.EMPTY_ID
                    && blocks.get(3) == (y == 0 ? stone : BlockType.EMPTY_ID), "stale or cross-key block payload at " + y);
            var env = holder.getComponent(EnvironmentSection.getComponentType());
            require(env != null && env.get(2, 0, 0) == ids[y] && env.get(2, 1, 0) == ids[1 - y]
                    && env.get(2, 31, 0) == ids[1] && env.get(3, 1, 0) == ids[y], "stale or cross-key environment at " + y);
        }
    }
}
