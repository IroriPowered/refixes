package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.ChunkTrackerSectionFence;
import com.hypixel.hytale.builtin.fluid.FluidSystems;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.CachedPacket;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.world.SetFluids;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FluidSystems.ReplicateChanges.class)
public abstract class MixinFluidReplicateSnapshotFenceV08 {

    @Unique
    private static final ThreadLocal<long[]> refixes$TICKET = ThreadLocal.withInitial(() -> new long[1]);

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/FluidSection;getCachedPacket(I)Ljava/util/concurrent/CompletableFuture;"),
            require = 1,
            allow = 1)
    private CompletableFuture<CachedPacket<SetFluids>> refixes$ticketBeforeRequest(
            FluidSection section,
            int chunkGridNetworkId,
            Operation<CompletableFuture<CachedPacket<SetFluids>>> original) {
        refixes$TICKET.get()[0] = ChunkTrackerSectionFence.SEQUENCE.incrementAndGet();
        return original.call(section, chunkGridNetworkId);
    }

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Ljava/util/concurrent/CompletableFuture;whenComplete(Ljava/util/function/BiConsumer;)Ljava/util/concurrent/CompletableFuture;"),
            require = 1,
            allow = 1)
    private CompletableFuture<CachedPacket<SetFluids>> refixes$fenceSnapshot(
            CompletableFuture<CachedPacket<SetFluids>> future,
            BiConsumer<CachedPacket<SetFluids>, Throwable> nativeAction,
            Operation<CompletableFuture<CachedPacket<SetFluids>>> original,
            @Local ObjectArrayList<PlayerRef> players,
            @Local FluidSection section,
            @Local World world,
            @Local(argsOnly = true) ChunkGrid parentChunkGrid) {
        if (!parentChunkGrid.isMainChunkGrid()) return original.call(future, nativeAction);
        int x = section.getX();
        int y = section.getY();
        int z = section.getZ();
        long captured = refixes$TICKET.get()[0];
        BiConsumer<CachedPacket<SetFluids>, Throwable> fenced = (packet, error) -> {
            if (error != null) {
                nativeAction.accept(packet, error);
                return;
            }
            for (PlayerRef player : players) {
                Ref<EntityStore> ref = player.getReference();
                if (ref == null || !ref.isValid()) continue;
                if (ref.getStore() != world.getEntityStore().getStore()) continue;
                ((ChunkTrackerSectionFence) player.getChunkTracker())
                        .refixes$writeSnapshot(captured, player.getPacketHandler(), packet, x, y, z, true);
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
            @Local FluidSection section,
            @Local(argsOnly = true) ChunkGrid parentChunkGrid,
            @Local ChunkTracker tracker) {
        if (!parentChunkGrid.isMainChunkGrid()) {
            original.call(handler, packet);
            return;
        }
        ((ChunkTrackerSectionFence) tracker)
                .refixes$writeDelta(handler, packet, section.getX(), section.getY(), section.getZ(), true);
    }
}
