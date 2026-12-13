package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.server.core.asset.type.responsecurve.ScaledXResponseCurve;
import com.hypixel.hytale.server.core.asset.type.responsecurve.config.ResponseCurve;
import com.hypixel.hytale.server.npc.decisionmaker.core.conditions.base.CurveCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin({ScaledXResponseCurve.class, CurveCondition.class})
public abstract class MixinMissingResponseCurve {

    @WrapOperation(
            method = {"lambda$static$4", "lambda$static$3"},
            at =
                    @At(
                            value = "NEW",
                            target =
                                    "(ILcom/hypixel/hytale/server/core/asset/type/responsecurve/config/ResponseCurve;)Lcom/hypixel/hytale/server/core/asset/type/responsecurve/config/ResponseCurve$Reference;"),
            require = 1,
            allow = 1)
    private static ResponseCurve.Reference refixes$referencePresentCurve(
            int index, ResponseCurve curve, Operation<ResponseCurve.Reference> original) {
        return curve == null ? null : original.call(index, curve);
    }
}
