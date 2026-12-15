package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import cc.irori.refixes.early.duck.SectionStashOrigin;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.server.core.entity.Dirty;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.chunk.ChunkColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.EntitySection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.component.SectionSavingSystem;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(SectionSavingSystem.class)
public abstract class MixinSectionStashSaveV08 {

    @ModifyExpressionValue(
            method = {"lambda$tick$0", "lambda$flushAllDirty$0"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection;needsSaving()Z"),
            require = 2,
            allow = 2)
    private static boolean refixes$saveStashedSection(
            boolean dirty,
            @Local ChunkSection section,
            @Local(argsOnly = true) ArchetypeChunk<ChunkStore> chunk,
            @Local int index) {
        var origin = (SectionStashOrigin) section;
        if (!origin.refixes$hasWritableStash()) return dirty;

        var column = section.getChunkColumnReference();
        var sections = column == null || !column.isValid()
                ? null
                : column.getStore().getComponent(column, ChunkColumn.getComponentType());
        var holders = sections == null ? null : sections.getSectionHolders();
        int y = section.getY();
        if (holders == null || y < 0 || y >= holders.length || holders[y] == null) {
            origin.refixes$setWritableStash(false);
            return dirty;
        }

        var entities = chunk.getComponent(index, EntitySection.getComponentType());
        var blocks = chunk.getComponent(index, BlockComponentSection.getComponentType());
        if (!dirty && (blocks == null || !blocks.needsSaving()) && !refixes$entitiesChanged(entities)) return false;

        section.markNeedsSaving();
        if (blocks != null) blocks.markAllBlocksNeedsSaving();
        if (entities != null) refixes$markStashedEntities(entities);
        holders[y] = null;
        origin.refixes$setWritableStash(false);
        return true;
    }

    @Unique
    private static boolean refixes$entitiesChanged(EntitySection entities) {
        if (entities == null) return false;
        if (entities.needsSaving()) return true;
        if (!entities.getEntityReferences().isEmpty()) {
            for (var ref : entities.getEntityReferences()) {
                var store = ref.getStore();
                if (refixes$entityChanged(
                        store.getComponent(ref, Dirty.getComponentType()),
                        store.getComponent(ref, TransformComponent.getComponentType()))) return true;
            }
        }
        var holders = entities.getEntityHolders();
        for (int i = 0; i < holders.size(); i++) {
            var holder = holders.get(i);
            if (refixes$entityChanged(
                    holder.getComponent(Dirty.getComponentType()),
                    holder.getComponent(TransformComponent.getComponentType()))) return true;
        }
        return false;
    }

    @Unique
    private static boolean refixes$entityChanged(Dirty dirty, TransformComponent transform) {
        return (dirty != null && (dirty.isDirty() || dirty.isSaving()))
                || (transform != null && transform.getStorageState() != null);
    }

    @Unique
    private static void refixes$markStashedEntities(EntitySection entities) {
        var holders = entities.getEntityHolders();
        var refs = entities.getEntityReferences();
        if (holders.isEmpty() && refs.isEmpty()) return;
        for (int i = 0; i < holders.size(); i++) {
            var dirty = holders.get(i).getComponent(Dirty.getComponentType());
            if (dirty != null) dirty.markDirty();
        }
        for (var ref : refs) {
            var dirty = ref.getStore().getComponent(ref, Dirty.getComponentType());
            if (dirty != null) dirty.markDirty();
        }
        entities.markNeedsSaving();
    }
}
