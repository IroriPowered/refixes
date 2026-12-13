package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.SaveInterval;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.lighting.FloodLightCalculation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FloodLightCalculation.class)
public class MixinFloodLightSaveInterval {

    @Redirect(
            method = {"updateLocalLight", "updateGlobalLight"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection;markNeedsSaving()V"),
            require = 2,
            allow = 2)
    private void refixes$coalesceLightChange(ChunkSection section) {
        ((SaveInterval) section).refixes$markBackgroundChange();
    }
}
