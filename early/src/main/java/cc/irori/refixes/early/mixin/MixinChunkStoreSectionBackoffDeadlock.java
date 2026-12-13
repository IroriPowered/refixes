package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import cc.irori.refixes.early.util.SectionLockHold;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.locks.StampedLock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkGrid.class)
public abstract class MixinChunkStoreSectionBackoffDeadlock {

    @WrapOperation(
            method = "getChunkReferenceAsync(JI)Ljava/util/concurrent/CompletableFuture;",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;writeLock()J"))
    private long refixes$trackColumnWriteLock(StampedLock lock, Operation<Long> original) {
        return refixes$track(lock, original);
    }

    @WrapOperation(
            method = "getChunkReferenceAsync(JI)Ljava/util/concurrent/CompletableFuture;",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;unlockWrite(J)V"))
    private void refixes$trackColumnUnlockWrite(StampedLock lock, long stamp, Operation<Void> original) {
        refixes$untrack(lock, stamp, original);
    }

    @IfHytale("<0.9.0-0")
    @WrapOperation(
            method = "getChunkSectionReferenceAsync(IIII)Ljava/util/concurrent/CompletableFuture;",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;writeLock()J"))
    private long refixes$trackSectionWriteLock(StampedLock lock, Operation<Long> original) {
        return refixes$track(lock, original);
    }

    @IfHytale("<0.9.0-0")
    @WrapOperation(
            method = "getChunkSectionReferenceAsync(IIII)Ljava/util/concurrent/CompletableFuture;",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;unlockWrite(J)V"))
    private void refixes$trackSectionUnlockWrite(StampedLock lock, long stamp, Operation<Void> original) {
        refixes$untrack(lock, stamp, original);
    }

    @Unique
    private static long refixes$track(StampedLock lock, Operation<Long> original) {
        long stamp = original.call(lock);
        SectionLockHold.acquire(lock);
        return stamp;
    }

    @Unique
    private static void refixes$untrack(StampedLock lock, long stamp, Operation<Void> original) {
        try {
            original.call(lock, stamp);
        } finally {
            SectionLockHold.release(lock);
        }
    }
}
