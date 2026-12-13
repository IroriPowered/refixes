package cc.irori.refixes.early.mixin;

import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.locks.StampedLock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkTracker.class)
public abstract class MixinChunkTrackerQueryReentry {

    @Shadow
    @Final
    private StampedLock lock;

    @Unique
    private Thread refixes$writeOwner;

    @WrapOperation(
            method = {
                "tick",
                "lambda$_loadSectionAsync$0",
                "lambda$_loadChunkAsync$0",
                "syncChunkGrids",
                "writeChunkGridPackets"
            },
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;writeLock()J"),
            require = 5,
            allow = 5)
    private long refixes$ownWriteV08(StampedLock target, Operation<Long> original) {
        long stamp = original.call(target);
        if (target == lock) refixes$writeOwner = Thread.currentThread();
        return stamp;
    }

    @WrapOperation(
            method = {
                "tick",
                "lambda$_loadSectionAsync$0",
                "lambda$_loadChunkAsync$0",
                "syncChunkGrids",
                "writeChunkGridPackets"
            },
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;unlockWrite(J)V"),
            require = 11,
            allow = 11)
    private void refixes$releaseWriteV08(StampedLock target, long stamp, Operation<Void> original) {
        if (target == lock) refixes$writeOwner = null;
        original.call(target, stamp);
    }

    @WrapOperation(
            method = {
                "isLoaded(J)Z",
                "isLoaded(III)Z",
                "getLoadedSectionsCount",
                "getLoadingSectionsCount",
                "getLoadedChunksDebug",
                "forEachLoadedSection",
                "isLoaded(Lcom/hypixel/hytale/server/core/universe/world/storage/ChunkGrid;J)Z",
                "isLoaded(Lcom/hypixel/hytale/server/core/universe/world/storage/ChunkGrid;III)Z",
                "isTrackingChunkGrid"
            },
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;readLock()J"),
            require = 9,
            allow = 9)
    private long refixes$ownedReadV08(StampedLock target, Operation<Long> original) {
        if (target == lock && refixes$writeOwner == Thread.currentThread()) return 0L;
        return original.call(target);
    }

    @WrapOperation(
            method = {
                "isLoaded(J)Z",
                "isLoaded(III)Z",
                "getLoadedSectionsCount",
                "getLoadingSectionsCount",
                "getLoadedChunksDebug",
                "forEachLoadedSection",
                "isLoaded(Lcom/hypixel/hytale/server/core/universe/world/storage/ChunkGrid;J)Z",
                "isLoaded(Lcom/hypixel/hytale/server/core/universe/world/storage/ChunkGrid;III)Z",
                "isTrackingChunkGrid"
            },
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;unlockRead(J)V"),
            require = 19,
            allow = 19)
    private void refixes$ownedReadReleaseV08(StampedLock target, long stamp, Operation<Void> original) {
        if (stamp == 0L) return;
        original.call(target, stamp);
    }
}
