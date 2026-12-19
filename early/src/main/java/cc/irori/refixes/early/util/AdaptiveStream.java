package cc.irori.refixes.early.util;

import com.hypixel.hytale.protocol.NetworkChannel;
import com.hypixel.hytale.protocol.io.PacketIO;
import com.hypixel.hytale.protocol.io.PacketStatsRecorder;
import com.hypixel.hytale.protocol.io.PacketStatsRecorder.PacketStatsEntry;
import com.hypixel.hytale.protocol.packets.world.SetAbsentChunks;
import com.hypixel.hytale.protocol.packets.world.SetChunk;
import com.hypixel.hytale.protocol.packets.world.SetChunkEnvironments;
import com.hypixel.hytale.protocol.packets.world.SetColumn;
import com.hypixel.hytale.protocol.packets.world.SetFluids;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import java.util.concurrent.atomic.AtomicBoolean;

public final class AdaptiveStream {
    private static final AtomicBoolean WARNED_MISSING_STATS = new AtomicBoolean();

    private final AdaptivePacing.Bounds bounds;
    private final AdaptivePacing pacing;
    private PacketStatsRecorder recorder;
    private PacketStatsEntry chunks;
    private PacketStatsEntry environments;
    private PacketStatsEntry fluids;
    private PacketStatsEntry columns;
    private PacketStatsEntry absent;
    private int applied;
    private boolean relinquished;
    private boolean clientBusy;

    public AdaptiveStream(AdaptivePacing.Bounds bounds) {
        this.bounds = bounds;
        pacing = new AdaptivePacing(bounds);
    }

    public int networkLimit() {
        return pacing.networkLimit();
    }

    public long estimatedBytesPerSecond() {
        return pacing.estimatedBytesPerSecond();
    }

    public boolean clientBusy() {
        return clientBusy;
    }

    private static long size(PacketStatsEntry entry) {
        return entry.getSentCompressedTotal() + (long) PacketIO.PACKET_HEADER_SIZE * entry.getSentCount();
    }

    public void tick(
            ChunkTracker tracker,
            PacketHandler handler,
            int worldLimit,
            long clientPressureUntilNs,
            boolean explicitTickCap) {
        if (relinquished) return;
        int current = tracker.getMaxSectionsPerSecond();
        int tickCap = tracker.getMaxSectionsPerTick();
        if (applied == 0
                ? explicitTickCap
                        || current != ChunkTracker.MAX_SECTIONS_PER_SECOND
                        || tickCap != ChunkTracker.MAX_SECTIONS_PER_TICK
                                && tickCap != ChunkTracker.MAX_SECTIONS_PER_TICK_CUBIC
                : current != applied || tickCap != bounds.perTick()) {
            relinquished = true;
            return;
        }
        var channel = handler.getChannel(NetworkChannel.Chunks);
        boolean writable = channel.isWritable();
        if (applied == 0 && !writable) return;
        PacketStatsRecorder stats = channel.getPacketStatsRecorder();
        if (stats == null || stats == PacketStatsRecorder.NOOP) {
            if (!WARNED_MISSING_STATS.get() && WARNED_MISSING_STATS.compareAndSet(false, true)) {
                Logs.logger()
                        .atWarning()
                        .log(
                                "AdaptiveChunkStreaming needs packet statistics on the Chunks channel. Connections without them keep their initial limits until statistics are available.");
            }
            if (applied != 0 && current != bounds.start()) {
                applied = bounds.start();
                tracker.setMaxSectionsPerSecond(applied);
            }
            recorder = null;
            return;
        }
        boolean changed = stats != recorder;
        if (changed) {
            recorder = stats;
            chunks = stats.getEntry(SetChunk.PACKET_ID);
            environments = stats.getEntry(SetChunkEnvironments.PACKET_ID);
            fluids = stats.getEntry(SetFluids.PACKET_ID);
            columns = stats.getEntry(SetColumn.PACKET_ID);
            absent = stats.getEntry(SetAbsentChunks.PACKET_ID);
        }
        int count = chunks.getSentCount();
        long total = chunks.getSentCompressedTotal()
                + (long) PacketIO.PACKET_HEADER_SIZE * count
                + size(environments)
                + size(fluids)
                + size(columns)
                + size(absent);
        long now = System.nanoTime();
        if (changed) pacing.reset(now, count, total);
        clientBusy = clientPressureUntilNs != 0 && clientPressureUntilNs - now > 0;
        if (applied == 0) tracker.setMaxSectionsPerTick(bounds.perTick());
        applied = pacing.update(now, count, total, writable, worldLimit, clientBusy);
        if (current != applied) tracker.setMaxSectionsPerSecond(applied);
    }
}
