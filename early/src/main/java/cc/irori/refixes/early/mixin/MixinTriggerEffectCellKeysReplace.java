package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import cc.irori.refixes.early.util.CellSet;
import com.hypixel.hytale.builtin.triggervolumes.effect.builtin.ReplaceBlockTypeEffect;
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(ReplaceBlockTypeEffect.class)
public abstract class MixinTriggerEffectCellKeysReplace {

    @WrapOperation(
            method = "execute",
            at = @At(value = "NEW", target = "()Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;"),
            require = 1,
            allow = 1)
    private LongOpenHashSet refixes$cellSet(Operation<LongOpenHashSet> original) {
        return new CellSet();
    }

    @WrapOperation(
            method = "replaceMatchedCell",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/util/FillerBlockUtil;isFootprintFree(Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;IIILcom/hypixel/hytale/server/core/asset/type/blockhitbox/BlockBoundingBoxes$RotatedVariantBoxes;)Z"),
            require = 1,
            allow = 1)
    private static boolean refixes$isFootprintFree(
            LongOpenHashSet occupied,
            int x,
            int y,
            int z,
            BlockBoundingBoxes.RotatedVariantBoxes boxes,
            Operation<Boolean> original) {
        return FillerBlockUtil.isFootprintFree(((CellSet) occupied).cells, x, y, z, boxes);
    }

    @WrapOperation(
            method = "replaceMatchedCell",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/util/FillerBlockUtil;markFootprint(Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;IIILcom/hypixel/hytale/server/core/asset/type/blockhitbox/BlockBoundingBoxes$RotatedVariantBoxes;)V"),
            require = 1,
            allow = 1)
    private static void refixes$markFootprint(
            LongOpenHashSet occupied,
            int x,
            int y,
            int z,
            BlockBoundingBoxes.RotatedVariantBoxes boxes,
            Operation<Void> original) {
        FillerBlockUtil.markFootprint(((CellSet) occupied).cells, x, y, z, boxes);
    }

    @WrapOperation(
            method = "replaceMatchedCell",
            at = @At(value = "INVOKE", target = "Lcom/hypixel/hytale/math/block/BlockUtil;pack(III)J"),
            require = 1,
            allow = 1)
    private static long refixes$skipPack(int x, int y, int z, Operation<Long> original) {
        return 0L;
    }

    @WrapOperation(
            method = "replaceMatchedCell",
            at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;add(J)Z"),
            require = 1,
            allow = 1)
    private static boolean refixes$addCell(
            LongOpenHashSet occupied,
            long packed,
            Operation<Boolean> original,
            @Local(argsOnly = true, ordinal = 0) int blockX,
            @Local(argsOnly = true, ordinal = 1) int blockY,
            @Local(argsOnly = true, ordinal = 2) int blockZ) {
        return ((CellSet) occupied).add(blockX, blockY, blockZ);
    }
}
