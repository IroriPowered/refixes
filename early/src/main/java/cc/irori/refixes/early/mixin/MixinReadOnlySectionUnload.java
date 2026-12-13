package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.component.SectionUnloadingSystem;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@IfHytale("<0.9.0-0")
@Mixin(SectionUnloadingSystem.class)
public abstract class MixinReadOnlySectionUnload {

    @ModifyArg(
            method =
                    "tryUnload(ILcom/hypixel/hytale/component/ArchetypeChunk;Lcom/hypixel/hytale/component/CommandBuffer;)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/storage/component/SectionUnloadingSystem;poll(Lcom/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection;Lcom/hypixel/hytale/server/core/modules/entity/player/ChunkTracker$ChunkVisibility;ZZZI)Lcom/hypixel/hytale/server/core/universe/world/storage/component/SectionUnloadingSystem$Poll;"),
            index = 3,
            require = 1,
            allow = 1)
    private static boolean refixes$unsavedPinsOnlyWhenSaving(
            boolean needsSaving, @Local(argsOnly = true) CommandBuffer<ChunkStore> commandBuffer) {
        return needsSaving
                && commandBuffer.getExternalData().getWorld().getWorldConfig().canSaveChunks();
    }
}
