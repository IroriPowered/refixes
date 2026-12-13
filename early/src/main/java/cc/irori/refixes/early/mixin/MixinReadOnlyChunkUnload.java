package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.component.ChunkUnloadingSystem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(ChunkUnloadingSystem.class)
public abstract class MixinReadOnlyChunkUnload {

    @WrapOperation(
            method = "tryUnload",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/WorldChunk;getNeedsSaving()Z"),
            require = 1,
            allow = 1)
    private static boolean refixes$unsavedPinsOnlyWhenSaving(
            WorldChunk worldChunk,
            Operation<Boolean> original,
            @Local(argsOnly = true) CommandBuffer<ChunkStore> commandBuffer) {
        return original.call(worldChunk)
                && commandBuffer.getExternalData().getWorld().getWorldConfig().canSaveChunks();
    }
}
