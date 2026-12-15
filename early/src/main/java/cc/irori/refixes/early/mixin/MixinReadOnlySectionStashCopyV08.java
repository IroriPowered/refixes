package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import cc.irori.refixes.early.duck.SectionStashOrigin;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.chunk.ChunkColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.PendingSpawnSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.IChunkLoader;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@IfHytale("<0.9.0-0")
@Mixin(ChunkGrid.class)
public abstract class MixinReadOnlySectionStashCopyV08 {

    @ModifyVariable(
            method = "lambda$getChunkSectionReferenceAsync$3",
            at = @At(value = "STORE", ordinal = 1),
            require = 1,
            allow = 1)
    private Holder<ChunkStore> refixes$installStashCopy(Holder<ChunkStore> stashed) {
        if (stashed == null) return null;
        ChunkGrid grid = (ChunkGrid) (Object) this;
        if (!(grid.getLoader() instanceof IChunkLoader.Cubic)) return stashed;
        return ChunkStore.REGISTRY.deserialize(ChunkStore.REGISTRY.serialize(stashed));
    }

    @ModifyExpressionValue(
            method = "lambda$getChunkSectionReferenceAsync$3",
            at =
                    @At(
                            value = "NEW",
                            target = "com/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection"),
            require = 1,
            allow = 1)
    private ChunkSection refixes$rememberWritableStash(ChunkSection section) {
        ChunkGrid grid = (ChunkGrid) (Object) this;
        if (grid.getLoader() instanceof IChunkLoader.Cubic
                && grid.getWorld().getWorldConfig().canSaveChunks()) {
            ((SectionStashOrigin) section).refixes$setWritableStash(true);
        }
        return section;
    }

    @Inject(method = "postLoadChunkSection", at = @At("TAIL"), require = 1, allow = 1)
    private void refixes$finishStashedSpawn(
            CallbackInfoReturnable<Ref<ChunkStore>> cir,
            @Local ChunkSection section,
            @Local(argsOnly = true, ordinal = 0) boolean newlyGenerated) {
        if (!newlyGenerated || section == null || !((SectionStashOrigin) section).refixes$hasWritableStash()) return;
        var column = section.getChunkColumnReference();
        if (column == null || !column.isValid()) return;
        var sections = column.getStore().getComponent(column, ChunkColumn.getComponentType());
        var holders = sections == null ? null : sections.getSectionHolders();
        int y = section.getY();
        if (holders != null && y >= 0 && y < holders.length && holders[y] != null) {
            holders[y].tryRemoveComponent(PendingSpawnSection.getComponentType());
        }
    }
}
