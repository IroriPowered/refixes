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
@Mixin(ChunkGrid.class)
public abstract class MixinReadOnlySectionStashCopyV08 {

    @ModifyVariable(
            method = "lambda$getChunkSectionReferenceAsync$3",
            at = @At(value = "STORE", ordinal = 1),
            require = 1,
            allow = 1)
    private Holder<ChunkStore> refixes$installStashCopy(
            Holder<ChunkStore> stashed,
            @Local(argsOnly = true, ordinal = 0) int y,
            @Local Holder<ChunkStore>[] holders) {
        if (stashed == null) return null;
        ChunkGrid grid = (ChunkGrid) (Object) this;
        if (!(grid.getLoader() instanceof IChunkLoader.Cubic)) return stashed;
        if (grid.getWorld().getWorldConfig().canSaveChunks()) {
            holders[y] = null;
            return stashed;
        }
        return ChunkStore.REGISTRY.deserialize(ChunkStore.REGISTRY.serialize(stashed));
    }
}
