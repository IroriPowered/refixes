package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.SaveInterval;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.component.SectionSavingSystem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionSavingSystem.class)
public class MixinSectionSaveInterval {

    @WrapOperation(
            method = "lambda$tick$0",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection;isSaving()Z"),
            require = 1,
            allow = 1)
    private static boolean refixes$waitBeforeSectionResave(
            ChunkSection section,
            Operation<Boolean> original,
            @Local(argsOnly = true, ordinal = 0) int[] dirtySections) {
        if (original.call(section)) return true;
        if (!((SaveInterval) section).refixes$savedRecently(System.nanoTime())) return false;
        dirtySections[0]++;
        return true;
    }
}
