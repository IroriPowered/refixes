package cc.irori.refixes.early.mixin;

import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import java.time.Instant;
import java.util.BitSet;
import java.util.concurrent.locks.StampedLock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockSection.class)
public class MixinBlockSectionTickingBitsTrim {
    @Unique
    private static final int REFIXES$EMPTY_TICKS = 300;

    @Unique
    private static final int REFIXES$EMPTY_BITS = 64;

    @Shadow
    @Final
    private StampedLock chunkSectionLock;

    @Shadow
    private BitSet tickingBlocks;

    @Shadow
    @Final
    @Mutable
    private BitSet tickingBlocksCopy;

    @Shadow
    @Final
    @Mutable
    private BitSet tickingWaitAdjacentBlocks;

    @Shadow
    private int tickingBlocksCount;

    @Shadow
    private int tickingBlocksCountCopy;

    @Shadow
    private int tickingWaitAdjacentBlockCount;

    @Unique
    private int refixes$emptyTicks;

    @Inject(method = "preTick", at = @At("RETURN"), require = 2)
    private void refixes$trimEmptyTickingBits(Instant gameTime, CallbackInfo ci) {
        if (tickingBlocksCount != 0 || tickingBlocksCountCopy != 0 || tickingWaitAdjacentBlockCount != 0) {
            refixes$emptyTicks = 0;
            return;
        }
        if (++refixes$emptyTicks < REFIXES$EMPTY_TICKS) return;
        refixes$emptyTicks = 0;
        if (tickingBlocks.size() <= REFIXES$EMPTY_BITS
                && tickingBlocksCopy.size() <= REFIXES$EMPTY_BITS
                && tickingWaitAdjacentBlocks.size() <= REFIXES$EMPTY_BITS) return;
        long stamp = chunkSectionLock.writeLock();
        try {
            if (tickingBlocksCount != 0 || tickingBlocksCountCopy != 0 || tickingWaitAdjacentBlockCount != 0) return;
            if (tickingBlocks.size() > REFIXES$EMPTY_BITS) tickingBlocks = new BitSet();
            if (tickingBlocksCopy.size() > REFIXES$EMPTY_BITS) tickingBlocksCopy = new BitSet();
            if (tickingWaitAdjacentBlocks.size() > REFIXES$EMPTY_BITS) tickingWaitAdjacentBlocks = new BitSet();
        } finally {
            chunkSectionLock.unlockWrite(stamp);
        }
    }
}
