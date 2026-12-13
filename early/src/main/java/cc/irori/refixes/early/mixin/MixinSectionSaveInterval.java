package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.SaveInterval;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.EntitySection;
import com.hypixel.hytale.server.core.universe.world.storage.component.SectionSavingSystem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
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
    private static boolean refixes$waitBeforeSectionResave(ChunkSection section, Operation<Boolean> original) {
        return original.call(section) || ((SaveInterval) section).refixes$savedRecently(System.nanoTime());
    }

    @WrapOperation(
            method = "lambda$tick$0",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/EntitySection;isSaving()Z"),
            require = 1,
            allow = 1)
    private static boolean refixes$waitBeforeEntitySectionResave(EntitySection section, Operation<Boolean> original) {
        return original.call(section) || ((SaveInterval) section).refixes$savedRecently(System.nanoTime());
    }

    @WrapOperation(
            method = "lambda$tick$0",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/BlockComponentSection;isSaving()Z"),
            require = 1,
            allow = 1)
    private static boolean refixes$waitBeforeBlockComponentSectionResave(
            BlockComponentSection section, Operation<Boolean> original) {
        return original.call(section) || ((SaveInterval) section).refixes$savedRecently(System.nanoTime());
    }
}
