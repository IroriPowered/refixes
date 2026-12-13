package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import cc.irori.refixes.early.util.CellSet;
import com.hypixel.hytale.builtin.triggervolumes.effect.builtin.ControlDoorsEffect;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.joml.Vector3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(ControlDoorsEffect.class)
public abstract class MixinTriggerEffectCellKeysDoors {

    @WrapOperation(
            method = "execute",
            at = @At(value = "NEW", target = "()Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;"),
            require = 1,
            allow = 1)
    private LongOpenHashSet refixes$cellSet(Operation<LongOpenHashSet> original) {
        return new CellSet();
    }

    @WrapOperation(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lcom/hypixel/hytale/math/block/BlockUtil;pack(III)J"),
            require = 1,
            allow = 1)
    private long refixes$skipPack(int x, int y, int z, Operation<Long> original) {
        return 0L;
    }

    @WrapOperation(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;add(J)Z"),
            require = 1,
            allow = 1)
    private boolean refixes$addCell(
            LongOpenHashSet set, long packed, Operation<Boolean> original, @Local Vector3i anchor) {
        return ((CellSet) set).add(anchor.x, anchor.y, anchor.z);
    }
}
