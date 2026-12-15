package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.duck.VerticalViewLimit;
import cc.irori.refixes.early.util.PatchCounters;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.math.iterator.SphereSpiralIterator;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkTracker.class)
public abstract class MixinChunkTrackerVerticalRadius {
    @Shadow
    private int sentViewRadiusSq;

    @Shadow
    private int hotRadiusSq;

    @Shadow
    private TransformComponent transformComponent;

    @Unique
    private int refixes$slabX = Integer.MIN_VALUE;

    @Unique
    private int refixes$slabY = Integer.MIN_VALUE;

    @Unique
    private int refixes$slabZ = Integer.MIN_VALUE;

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lcom/hypixel/hytale/math/iterator/SphereSpiralIterator;configure(I)V"),
            require = 2,
            allow = 2)
    private void refixes$configureSlab(
            SphereSpiralIterator iterator,
            int radius,
            Operation<Void> original,
            @Local(argsOnly = true) CommandBuffer<EntityStore> commandBuffer) {
        original.call(iterator, radius);
        VerticalViewLimit limit = (VerticalViewLimit) (Object) iterator;
        int maxDy = VerticalViewLimit.NONE;
        int configured = EarlyOptions.CUBIC_VERTICAL_RADIUS.get();
        if (configured > 0
                && configured < radius
                && commandBuffer.getExternalData().getWorld().getChunkStore().supportsCubicSections()) {
            maxDy = configured;
            if (PatchCounters.ENABLED) PatchCounters.CUBIC_VERTICAL_RADIUS.countReached();
        }
        var position = transformComponent.getPosition();
        int chunkX = MathUtil.floor(position.x()) >> ChunkUtil.BITS;
        int chunkY = MathUtil.floor(position.y()) >> ChunkUtil.BITS;
        int chunkZ = MathUtil.floor(position.z()) >> ChunkUtil.BITS;
        int previous = limit.refixes$getMaxDy();
        if (previous != maxDy) {
            sentViewRadiusSq = 0;
            hotRadiusSq = 0;
        } else if (maxDy != VerticalViewLimit.NONE && refixes$slabY != Integer.MIN_VALUE) {
            int fresh = Integer.MAX_VALUE;
            if (chunkY != refixes$slabY) fresh = Math.max(0, maxDy - Math.abs(chunkY - refixes$slabY));
            else if (chunkX != refixes$slabX || chunkZ != refixes$slabZ) fresh = maxDy + 1;
            if (fresh != Integer.MAX_VALUE) {
                int freshSq = fresh * fresh;
                if (sentViewRadiusSq > freshSq) sentViewRadiusSq = freshSq;
                if (hotRadiusSq > freshSq) hotRadiusSq = freshSq;
            }
        }
        refixes$slabX = chunkX;
        refixes$slabY = chunkY;
        refixes$slabZ = chunkZ;
        limit.refixes$setMaxDy(maxDy);
    }
}
