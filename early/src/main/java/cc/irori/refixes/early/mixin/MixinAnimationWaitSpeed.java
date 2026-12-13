package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.protocol.ItemAnimation;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(Interaction.class)
public abstract class MixinAnimationWaitSpeed {

    @WrapOperation(
            method = "getAnimationDuration",
            at = @At(value = "FIELD", target = "Lcom/hypixel/hytale/protocol/ItemAnimation;speed:F", opcode = 180),
            require = 1,
            allow = 1)
    private float refixes$inverseSpeed(ItemAnimation itemAnimation, Operation<Float> original) {
        float speed = original.call(itemAnimation);
        float playback = speed != 0 ? speed : 1;
        return playback > 0 ? 1 / playback : 0;
    }
}
