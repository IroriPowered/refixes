package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.ExistingTerrainMap;
import com.hypixel.hytale.protocol.packets.worldmap.MapImage;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.hypixel.hytale.server.core.universe.world.WorldMapImageTracker")
public abstract class MixinWorldMapImageTrackerMissingTerrain {
    @Shadow
    @Final
    private LongSet discarded;

    @Shadow
    @Final
    private LongSet reloads;

    @Shadow
    @Final
    private Long2ObjectOpenHashMap<CompletableFuture<MapImage>> requests;

    @Unique
    private ExistingTerrainMap refixes$terrain;

    @Unique
    private final LongOpenHashSet refixes$requested = new LongOpenHashSet();

    @Inject(method = "requestedIndices", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void refixes$skipTerrainProbes(CallbackInfoReturnable<LongSet> cir) {
        if (refixes$terrain == null) return;
        LongOpenHashSet requested = refixes$requested;
        requested.clear();
        ObjectIterator<Long2ObjectMap.Entry<CompletableFuture<MapImage>>> iterator =
                requests.long2ObjectEntrySet().fastIterator();
        while (iterator.hasNext()) {
            Long2ObjectMap.Entry<CompletableFuture<MapImage>> entry = iterator.next();
            if (refixes$terrain.advance(entry.getLongKey(), entry.getValue())) requested.add(entry.getLongKey());
        }
        cir.setReturnValue(requested);
    }

    @Inject(method = "processReloads", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$holdMissingReloads(
            int maxRequests,
            LongFunction<CompletableFuture<MapImage>> requestImage,
            @Coerce Object deliver,
            CallbackInfo ci) {
        if (requestImage instanceof ExistingTerrainMap terrain) {
            refixes$terrain = terrain;
            terrain.recheck(reloads, maxRequests);
        } else if (refixes$terrain != null) {
            refixes$terrain.clear();
            refixes$terrain = null;
        }
    }

    @WrapWithCondition(
            method = {"pollImage", "processReadyImages"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/WorldMapImageTracker;recordFailure(J)V",
                            ordinal = 1),
            require = 2,
            allow = 2)
    private boolean refixes$keepMissingTerrain(
            @Coerce Object tracker, long index, @Local CompletableFuture<MapImage> future) {
        return refixes$terrain == null || !refixes$terrain.settleMissing(index, future);
    }

    @Inject(method = "recordFailure", at = @At("TAIL"), require = 1, allow = 1)
    private void refixes$delayFailedRetry(long index, CallbackInfo ci) {
        if (refixes$terrain != null && !discarded.contains(index)) refixes$terrain.deferFailure(index);
    }

    @Inject(method = "deferReloads", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$parkMissingReloads(LongList indices, CallbackInfo ci) {
        if (refixes$terrain == null) return;
        for (int i = 0; i < indices.size(); i++) {
            long index = indices.getLong(i);
            if (refixes$terrain.isWaiting(index)) reloads.remove(index);
        }
    }

    @Inject(method = "isSettled", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void refixes$skipMissingTerrain(long index, CallbackInfoReturnable<Boolean> cir) {
        ExistingTerrainMap terrain = refixes$terrain;
        if (terrain != null && terrain.isWaiting(index)) cir.setReturnValue(true);
    }

    @Inject(method = "queueReloads", at = @At("TAIL"), require = 1, allow = 1)
    private void refixes$forgetReloadedTerrain(LongSet indices, boolean onlyTracked, CallbackInfo ci) {
        if (refixes$terrain != null) refixes$terrain.forget(indices);
    }

    @Inject(method = "unloadOutside", at = @At("TAIL"), require = 1, allow = 1)
    private void refixes$forgetHiddenTerrain(LongPredicate visible, LongConsumer unload, CallbackInfo ci) {
        if (refixes$terrain != null) refixes$terrain.retain(visible);
    }

    @Inject(method = "clear", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$forgetMissingTerrain(CallbackInfo ci) {
        if (refixes$terrain != null) refixes$terrain.clear();
        refixes$terrain = null;
    }
}
