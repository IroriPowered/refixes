package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.IChunkLoader;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@IfHytale("<0.9.0-0")
@Mixin(targets = "com.hypixel.hytale.server.core.universe.world.chunk.systems.ChunkSystems$OnSectionLoad")
public abstract class MixinReadOnlySectionStashV08 {

    @ModifyVariable(method = "onEntityAdded", at = @At("STORE"), require = 1, allow = 1)
    private Holder<ChunkStore>[] refixes$keepStashedOriginal(Holder<ChunkStore>[] holders, @Local ChunkGrid chunkGrid) {
        return keepsStashedSections(chunkGrid) ? null : holders;
    }

    private static boolean keepsStashedSections(ChunkGrid chunkGrid) {
        return chunkGrid.getLoader() instanceof IChunkLoader.Cubic
                && !chunkGrid.getWorld().getWorldConfig().canSaveChunks();
    }
}
