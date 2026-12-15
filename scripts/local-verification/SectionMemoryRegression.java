package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;
import static local.hyinit.verify.SectionBackoffRegression.fieldValue;

import cc.irori.refixes.early.EarlyOptions;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.CachedPacket;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.world.SectionEnvironmentsMode;
import com.hypixel.hytale.protocol.packets.world.SetChunk;
import com.hypixel.hytale.protocol.packets.world.SetChunkEnvironments;
import com.hypixel.hytale.protocol.packets.world.SetFluids;
import com.hypixel.hytale.server.core.asset.type.blocktick.BlockTickStrategy;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.environment.config.Environment;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.EnvironmentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import java.lang.foreign.MemorySegment;
import java.lang.ref.SoftReference;
import java.time.Instant;
import java.util.Arrays;
import java.util.BitSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.StampedLock;

final class SectionMemoryRegression {
    private SectionMemoryRegression() {}

    static void run() throws Exception {
        if (EarlyOptions.isMixinEnabled("MixinBlockSectionTickingBitsTrim")) idleTicks();
        if (EarlyOptions.isMixinEnabled("MixinSectionPacketCacheRelease")) {
            fluidPackets();
            blockPackets();
            environmentPackets();
            System.out.println("[LocalVerify] Pending packet sharing, completion order and delayed grid delivery PASS");
        }
    }

    private static void idleTicks() throws Exception {
        BlockSection section = new BlockSection();
        int last = ChunkUtil.SIZE_BLOCKS - 1;
        Instant now = Instant.EPOCH;
        for (int i = 0; i < 300; i++) section.preTick(now);
        for (int window = 0; window < 2; window++) {
            section.setTicking(last, true);
            section.setTicking(last, false);
            for (int i = 0; i < 299; i++) section.preTick(now);
            require(tickingBits(section, "tickingBlocks").size() > 64, "trimmed before the idle window elapsed");
            section.preTick(now);
            require(tickingBits(section, "tickingBlocks").size() <= 64, "missed between-tick growth in window " + window);
        }
        section.setTicking(last, true);
        section.preTick(now);
        require(section.forEachTicking(null, null, 0, (a, b, x, y, z, id) ->
                BlockTickStrategy.WAIT_FOR_ADJACENT_CHUNK_LOAD) == 1, "missing initial tick");
        for (int i = 0; i < 320; i++) section.preTick(now);
        section.mergeTickingBlocks();
        require(section.isTicking(last), "idle trimming lost a block waiting for a neighbor");
        section.preTick(now);
        require(section.forEachTicking(null, null, 0, (a, b, x, y, z, id) -> BlockTickStrategy.SLEEP) == 1,
                "the adjacent chunk failed to wake the block");
        section.scheduleTick(last, now.plusSeconds(60));
        for (int i = 0; i < 300; i++) section.preTick(now);
        for (String name : new String[]{"tickingBlocks", "tickingBlocksCopy", "tickingWaitAdjacentBlocks"}) {
            BitSet bits = tickingBits(section, name);
            require(bits.size() <= 64 && bits.isEmpty(), "idle section retained an oversized " + name);
        }
        section.preTick(now.plusSeconds(61));
        require(section.forEachTicking(null, null, 0, (a, b, x, y, z, id) -> {
            require(ChunkUtil.indexBlock(x, y, z) == last, "delayed tick moved to a different block");
            return BlockTickStrategy.CONTINUE;
        }) == 1 && section.isTicking(last), "delayed tick did not reactivate after trimming");
        System.out.println("[LocalVerify] Idle section, adjacent and scheduled ticks PASS");
    }

    private static BitSet tickingBits(BlockSection section, String name) throws Exception {
        return (BitSet) fieldValue(BlockSection.class, section, name);
    }

    private static void fluidPackets() throws Exception {
        FluidSection section = new FluidSection();
        section.load(-7, 2, 9);
        StampedLock lock = (StampedLock) fieldValue(FluidSection.class, section, "lock");
        long stamp = lock.writeLock();
        CompletableFuture<CachedPacket<SetFluids>> first;
        SoftReference<?> cached;
        try {
            first = section.getCachedPacket(0);
            cached = (SoftReference<?>) fieldValue(FluidSection.class, section, "cachedPacket");
            require(!first.isDone() && first == section.getCachedPacket(0), "duplicate pending serialization");
        } finally {
            lock.unlockWrite(stamp);
        }
        var empty = released(first, cached);
        section.setFluid(12, Fluid.UNKNOWN_ID, (byte) 3);
        var second = section.getCachedPacket(17);
        var filled = released(second, (SoftReference<?>) fieldValue(FluidSection.class, section, "cachedPacket"));
        var third = section.getCachedPacket(17);
        require(third != second, "section did not rebuild the fluid packet");
        var rebuilt = released(third, (SoftReference<?>) fieldValue(FluidSection.class, section, "cachedPacket"));
        var before = SetFluids.toObject(bytes(empty));
        var after = SetFluids.toObject(bytes(filled));
        require(before.chunkGridNetworkId == 0 && after.chunkGridNetworkId == 17
                        && after.x == -7 && after.y == 2 && after.z == 9 && !Arrays.equals(before.data, after.data)
                        && after.equals(SetFluids.toObject(bytes(rebuilt))),
                "fluid data or destination changed after cache release");
    }

    private static void blockPackets() throws Exception {
        class DelayedSection extends BlockSection {
            final CompletableFuture<byte[]> captured = new CompletableFuture<>();
            final CompletableFuture<Void> resume = new CompletableFuture<>();

            @Override
            public byte[] serializeForPacket() {
                byte[] data = super.serializeForPacket();
                if (captured.complete(data)) resume.orTimeout(20, TimeUnit.SECONDS).join();
                return data;
            }
        }
        var section = new DelayedSection();
        section.set(12, BlockType.UNKNOWN_ID, 0, 0);
        var first = section.getCachedChunkPacket(0, -7, 2, 9);
        var firstCache = (SoftReference<?>) fieldValue(BlockSection.class, section, "cachedChunkPacket");
        try {
            var oldData = section.captured.get(10, TimeUnit.SECONDS);
            require(first == section.getCachedChunkPacket(0, -7, 2, 9), "duplicate pending block serialization");
            section.set(423, BlockType.UNKNOWN_ID, 0, 0);
            section.invalidate();
            var second = section.getCachedChunkPacket(17, -7, 2, 9);
            var secondCache = (SoftReference<?>) fieldValue(BlockSection.class, section, "cachedChunkPacket");
            var newer = released(second, secondCache);
            var newData = section.serializeForPacket();
            require(!first.isDone() && !Arrays.equals(oldData, newData), "expected distinct overlapping block generations");

            var lock = (StampedLock) fieldValue(BlockSection.class, section, "chunkSectionLock");
            long stamp = lock.writeLock();
            CompletableFuture<CachedPacket<SetChunk>> third;
            CachedPacket<SetChunk> older;
            try {
                third = section.getCachedChunkPacket(23, -7, 2, 9);
                section.resume.complete(null);
                older = released(first, firstCache);
                require(!third.isDone() && third == section.getCachedChunkPacket(23, -7, 2, 9),
                        "late completion discarded a newer pending block serialization");
            } finally {
                lock.unlockWrite(stamp);
            }
            var thirdCache = (SoftReference<?>) fieldValue(BlockSection.class, section, "cachedChunkPacket");
            var latest = released(third, thirdCache);
            require(new SetChunk(0, -7, 2, 9, null, null, oldData).equals(SetChunk.toObject(bytes(older)))
                            && new SetChunk(17, -7, 2, 9, null, null, newData).equals(SetChunk.toObject(bytes(newer)))
                            && new SetChunk(23, -7, 2, 9, null, null, newData).equals(SetChunk.toObject(bytes(latest))),
                    "block packet data or destination crossed generations");
        } finally {
            section.resume.complete(null);
        }
    }

    private static void environmentPackets() throws Exception {
        var section = new EnvironmentSection();
        var first = section.getCachedPacket(0, -7, 2, 9);
        var before = released(first, (SoftReference<?>) fieldValue(EnvironmentSection.class, section, "cachedPacket"));
        var second = section.getCachedPacket(17, 8, 3, -6);
        var after = released(second, (SoftReference<?>) fieldValue(EnvironmentSection.class, section, "cachedPacket"));
        byte[] uniform = {(byte) SectionEnvironmentsMode.Uniform.getValue(), (byte) Environment.UNKNOWN_ID};
        require(new SetChunkEnvironments(0, -7, 2, 9, uniform).equals(SetChunkEnvironments.toObject(bytes(before)))
                        && new SetChunkEnvironments(17, 8, 3, -6, uniform).equals(SetChunkEnvironments.toObject(bytes(after))),
                "stale environment packet data or grid after cache release");
    }

    private static <T extends ToClientPacket> CachedPacket<T> released(
            CompletableFuture<CachedPacket<T>> future, SoftReference<?> cached) throws Exception {
        var packet = future.get(10, TimeUnit.SECONDS);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (cached.get() != null && System.nanoTime() < deadline) Thread.sleep(1);
        require(cached.get() == null, "completed packet still retained by the section cache");
        return packet;
    }

    private static MemorySegment bytes(CachedPacket<?> packet) {
        var bytes = MemorySegment.ofArray(new byte[packet.computeSize()]);
        require(packet.serialize(bytes, 0) == bytes.byteSize(), "cached packet truncated after release");
        return bytes;
    }
}
