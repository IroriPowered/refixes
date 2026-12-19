package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.accessor.ExistingTerrainAccess;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.worldmap.provider.chunk.ImageBuilder;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ImageBuilder.class)
public abstract class MixinImageBuilderExistingTerrain {

    @Shadow
    private World world;

    @Redirect(
            method = {"fetchChunk", "sampleNeighborsSync"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/storage/ChunkStore;getChunkReferenceAsync(JI)Ljava/util/concurrent/CompletableFuture;"),
            require = 9,
            allow = 9)
    private CompletableFuture<Ref<ChunkStore>> refixes$loadWithoutGenerating(ChunkStore store, long index, int flags) {
        if (world.getWorldMapManager().getWorldMapSettings().getWorldMapArea() != null) {
            return store.getChunkReferenceAsync(index, flags);
        }
        return ((ExistingTerrainAccess) store).refixes$getExistingChunk(index);
    }

    @ModifyExpressionValue(
            method = "lambda$sampleNeighborsSync$8",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/worldmap/provider/chunk/ImageBuilder;isRequestedByAnyPlayer()Z"),
            require = 1,
            allow = 1)
    private boolean refixes$keepIncompleteTile(boolean requested) {
        return requested && world.getWorldMapManager().getWorldMapSettings().getWorldMapArea() != null;
    }
}
