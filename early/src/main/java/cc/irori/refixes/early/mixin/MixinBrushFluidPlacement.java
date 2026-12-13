package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.builtin.buildertools.scriptedbrushes.BrushConfigEditStore;
import com.hypixel.hytale.builtin.buildertools.utils.Material;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(BrushConfigEditStore.class)
public abstract class MixinBrushFluidPlacement {

    @WrapOperation(
            method = "setMaterialWithFiller",
            at = @At(value = "INVOKE", target = "Lcom/hypixel/hytale/builtin/buildertools/utils/Material;isFluid()Z"),
            require = 1,
            allow = 1)
    private boolean refixes$placeFluidThroughFiller(Material material, Operation<Boolean> original) {
        return false;
    }

    @WrapOperation(
            method = "setMaterialWithFiller",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/builtin/buildertools/scriptedbrushes/BrushConfigEditStore;setFluid(IIIIB)Z",
                            ordinal = 1),
            require = 1,
            allow = 1)
    private boolean refixes$setMaterialFluid(
            BrushConfigEditStore store,
            int x,
            int y,
            int z,
            int fluidId,
            byte fluidLevel,
            Operation<Boolean> original,
            @Local(argsOnly = true) Material material) {
        if (material.getFluidId() == Fluid.EMPTY_ID) return original.call(store, x, y, z, fluidId, fluidLevel);
        return original.call(store, x, y, z, material.getFluidId(), material.getFluidLevel());
    }
}
