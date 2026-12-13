package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.ChunkTrackerSectionFence;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.CachedPacket;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.world.SetChunk;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.systems.ChunkSystems;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkSystems.ReplicateChanges.class)
public abstract class MixinReplicateSnapshotFenceV08 {

    @Unique
    private static final ThreadLocal<long[]> refixes$TICKET = ThreadLocal.withInitial(() -> new long[1]);

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/BlockSection;getAndClearChangedPositions()Lit/unimi/dsi/fastutil/ints/IntOpenHashSet;"),
            require = 1,
            allow = 1)
    private IntOpenHashSet refixes$refreshCachedSnapshot(
            BlockSection blockSection, Operation<IntOpenHashSet> original) {
        IntOpenHashSet changes = original.call(blockSection);
        if (!changes.isEmpty()) blockSection.invalidate();
        return changes;
    }

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/BlockSection;getCachedChunkPacket(IIII)Ljava/util/concurrent/CompletableFuture;"),
            require = 1,
            allow = 1)
    private CompletableFuture<CachedPacket<SetChunk>> refixes$ticketBeforeRequest(
            BlockSection blockSection,
            int chunkGridNetworkId,
            int x,
            int y,
            int z,
            Operation<CompletableFuture<CachedPacket<SetChunk>>> original) {
        refixes$TICKET.get()[0] = ChunkTrackerSectionFence.SEQUENCE.incrementAndGet();
        return original.call(blockSection, chunkGridNetworkId, x, y, z);
    }

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"),
            require = 1,
            allow = 1)
    private CompletableFuture<Void> refixes$fenceSnapshot(
            CompletableFuture<CachedPacket<SetChunk>> future,
            Consumer<CachedPacket<SetChunk>> nativeAction,
            Operation<CompletableFuture<Void>> original,
            @Local ObjectArrayList<PlayerRef> players,
            @Local ChunkSection section,
            @Local(argsOnly = true) ChunkGrid parentChunkGrid,
            @Local(argsOnly = true) Store<ChunkStore> store) {
        if (!parentChunkGrid.isMainChunkGrid()) return original.call(future, nativeAction);
        int x = section.getX();
        int y = section.getY();
        int z = section.getZ();
        long captured = refixes$TICKET.get()[0];
        World world = store.getExternalData().getWorld();
        Consumer<CachedPacket<SetChunk>> fenced = packet -> {
            for (PlayerRef player : players) {
                Ref<EntityStore> ref = player.getReference();
                if (ref == null || !ref.isValid()) continue;
                if (ref.getStore() != world.getEntityStore().getStore()) continue;
                ((ChunkTrackerSectionFence) player.getChunkTracker())
                        .refixes$writeSnapshot(captured, player.getPacketHandler(), packet, x, y, z, false);
            }
        };
        return original.call(future, fenced);
    }

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/io/PacketHandler;writeNoCache(Lcom/hypixel/hytale/protocol/ToClientPacket;)V"),
            require = 2,
            allow = 2)
    private void refixes$orderDelta(
            PacketHandler handler,
            ToClientPacket packet,
            Operation<Void> original,
            @Local ChunkSection section,
            @Local(argsOnly = true) ChunkGrid parentChunkGrid,
            @Local ChunkTracker tracker) {
        if (!parentChunkGrid.isMainChunkGrid()) {
            original.call(handler, packet);
            return;
        }
        ((ChunkTrackerSectionFence) tracker)
                .refixes$writeDelta(handler, packet, section.getX(), section.getY(), section.getZ(), false);
    }

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/modules/entity/player/ChunkTracker;isLoaded(Lcom/hypixel/hytale/server/core/universe/world/storage/ChunkGrid;III)Z"),
            require = 2,
            allow = 2)
    private boolean refixes$markSkippedWhileLoading(
            ChunkTracker tracker, ChunkGrid chunkGrid, int x, int y, int z, Operation<Boolean> original) {
        if (original.call(tracker, chunkGrid, x, y, z)) return true;
        if (!chunkGrid.isMainChunkGrid()) return false;
        if (((ChunkTrackerSectionFence) tracker).refixes$markDirtyIfStillLoading(x, y, z)) return false;
        return original.call(tracker, chunkGrid, x, y, z);
    }
}
