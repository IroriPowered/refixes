package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldMapTracker;
import com.hypixel.hytale.server.core.universe.world.worldmap.WorldMapSettings;
import com.hypixel.hytale.server.core.universe.world.worldmap.provider.chunk.ChunkWorldMap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldMapTracker.class)
public abstract class MixinWorldMapLookahead {
    @Shadow
    private Integer viewRadiusOverride;

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/WorldMapTracker;updateWorldMap(Lcom/hypixel/hytale/server/core/universe/world/World;FLcom/hypixel/hytale/server/core/universe/world/worldmap/WorldMapSettings;III)V"),
            require = 1,
            allow = 1)
    private void refixes$capLookahead(
            WorldMapTracker tracker,
            World world,
            float dt,
            WorldMapSettings settings,
            int radius,
            int x,
            int z,
            Operation<Void> original) {
        int cap = EarlyOptions.WORLD_MAP_LOOKAHEAD_CHUNKS.get();
        if (cap > 0
                && cap < radius
                && viewRadiusOverride == null
                && settings.getWorldMapArea() == null
                && world.getWorldMapManager().getGenerator() instanceof ChunkWorldMap) {
            radius = cap;
        }
        original.call(tracker, world, dt, settings, radius, x, z);
    }
}
