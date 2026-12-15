package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.duck.SaveInterval;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.lighting.FloodLightCalculation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FloodLightCalculation.class)
public class MixinFloodLightSaveInterval {
    @Unique
    private static final boolean REFIXES$DEFER_LOCAL_LIGHT = EarlyOptions.isMixinEnabled("MixinBlockSectionSaveMarks");

    @Redirect(
            method = "updateLocalLight",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection;markNeedsSaving()V"),
            require = 1,
            allow = 1)
    private void refixes$coalesceLocalLightChange(ChunkSection section) {
        if (REFIXES$DEFER_LOCAL_LIGHT) {
            ((SaveInterval) section).refixes$markBackgroundChange();
        } else {
            section.markNeedsSaving();
        }
    }

    @Redirect(
            method = "updateGlobalLight",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection;markNeedsSaving()V"),
            require = 1,
            allow = 1)
    private void refixes$coalesceGlobalLightChange(ChunkSection section) {
        ((SaveInterval) section).refixes$markBackgroundChange();
    }
}
