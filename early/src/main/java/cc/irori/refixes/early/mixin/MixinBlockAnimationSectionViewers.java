package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(targets = "com.hypixel.hytale.server.core.modules.blockanimation.BlockAnimationSystems$ReplicateChanges")
public abstract class MixinBlockAnimationSectionViewers {

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/modules/entity/player/ChunkTracker;isLoaded(Lcom/hypixel/hytale/server/core/universe/world/storage/ChunkGrid;J)Z"),
            require = 1,
            allow = 1)
    private boolean refixes$sectionLoaded(
            ChunkTracker tracker,
            ChunkGrid chunkGrid,
            long chunkIndex,
            Operation<Boolean> original,
            @Local ChunkSection chunkSection) {
        return tracker.isLoaded(chunkGrid, chunkSection.getX(), chunkSection.getY(), chunkSection.getZ());
    }
}
