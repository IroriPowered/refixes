package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.SectionLockHold;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.StampedLock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid$LoadState")
public abstract class MixinChunkStoreLoadStateFail {

    @Shadow
    int flags;

    @Shadow
    CompletableFuture<Ref<ChunkStore>> future;

    @Shadow
    Throwable throwable;

    @WrapOperation(
            method = "fail",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;writeLock()J"))
    private long refixes$skipHeldWriteLock(StampedLock lock, Operation<Long> original) {
        return SectionLockHold.heldByCurrentThread(lock) ? 0L : original.call(lock);
    }

    @WrapOperation(
            method = "fail",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/StampedLock;unlockWrite(J)V"))
    private void refixes$skipHeldUnlockWrite(StampedLock lock, long stamp, Operation<Void> original) {
        if (stamp != 0L) original.call(lock, stamp);
    }

    @Inject(method = "checkAndResetBackoff()Z", at = @At("HEAD"))
    private void refixes$clearFailedBeforeRetry(CallbackInfoReturnable<Boolean> cir) {
        refixes$clearFailedChain();
    }

    @Unique
    private boolean refixes$clearFailedChain() {
        if (this.throwable == null) return false;
        if (this.future == null || !this.future.isCompletedExceptionally()) return false;
        this.flags = GetChunkFlags.NONE;
        this.future = null;
        return true;
    }
}
