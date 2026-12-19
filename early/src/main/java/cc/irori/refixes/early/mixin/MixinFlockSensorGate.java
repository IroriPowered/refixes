package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.accessor.EntityFilterFlockAccess;
import cc.irori.refixes.early.util.FlockSearch;
import cc.irori.refixes.early.util.PatchCounters;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.function.predicate.QuadPredicate;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.flock.corecomponents.EntityFilterFlock;
import com.hypixel.hytale.server.npc.components.SortBufferProviderResource;
import com.hypixel.hytale.server.npc.corecomponents.ISensorEntityCollector;
import com.hypixel.hytale.server.npc.corecomponents.entity.SensorEntity;
import com.hypixel.hytale.server.npc.corecomponents.entity.SensorEntityBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.role.support.EntityList;
import com.hypixel.hytale.server.npc.role.support.PositionCache;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SensorEntityBase.class)
public abstract class MixinFlockSensorGate {
    @Shadow
    @Final
    protected boolean multiTarget;

    @Shadow
    @Final
    protected ISensorEntityCollector collector;

    @Shadow
    protected int currentVisSensorColorIndex;

    @WrapWithCondition(
            method = "findPlayerOrEntity",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/npc/role/support/PositionCache;processNPCsInRange(Lcom/hypixel/hytale/component/Ref;DDZLcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/npc/instructions/ExecutionSupport;Lcom/hypixel/hytale/function/predicate/QuadPredicate;Ljava/lang/Object;Ljava/lang/Object;Lcom/hypixel/hytale/component/ComponentAccessor;)V"))
    private boolean refixes$scanNpcs(
            PositionCache cache,
            Ref<EntityStore> ref,
            double minRange,
            double range,
            boolean projected,
            Ref<EntityStore> ignored,
            ExecutionSupport executionSupport,
            QuadPredicate<?, Ref<EntityStore>, ExecutionSupport, ?> filter,
            Object sensor,
            Object source,
            ComponentAccessor<EntityStore> accessor) {
        if (projected
                || multiTarget
                || collector != ISensorEntityCollector.DEFAULT
                || sensor.getClass() != SensorEntity.class) {
            return true;
        }
        SensorEntity mob = (SensorEntity) sensor;
        if (mob.isGetPlayers() || mob.isExcludingOwnType() || mob.componentCount() == 0) return true;

        var first = mob.getComponent(0);
        if (!(first instanceof EntityFilterFlockAccess flock) || first.getClass() != EntityFilterFlock.class)
            return true;
        var type = flock.refixes$notMemberType();
        if (type == null) return true;

        var debug = executionSupport.getDebugSupport();
        if (debug.isVisSensorRanges()
                || currentVisSensorColorIndex >= 0
                || !debug.getDebugFlags().isEmpty()) return true;
        if (cache.getClass() != PositionCache.class) return true;
        EntityList npcs = cache.getNpcs();
        if (!(npcs instanceof FlockSearch list)
                || npcs.getClass() != EntityList.class
                || !list.refixes$nativeNpcValidator()
                || npcs.getBucketCount() == 0) return true;
        Store<EntityStore> store = ref.getStore();
        if (store != accessor || store.getClass() != Store.class || !store.isInThread() || store.isShutdown())
            return true;
        if (PatchCounters.ENABLED) PatchCounters.FLOCK_SENSOR_GATE.countReached();
        int min = (int) (minRange * minRange);
        int max = (int) (range * range);
        int start = npcs.getFirstBucketIndex(min);
        if (start < 0) return true;
        int last = npcs.getLastBucketIndex(max);
        var buffers =
                store.getResource(SortBufferProviderResource.getResourceType()).getSortBufferProvider();
        scan:
        for (int i = start; i <= last; i++) {
            var bucket = npcs.getBucket(i);
            if (bucket.isEmpty()) continue;
            if (bucket.isUnsorted()) bucket.sort(buffers);
            var items = bucket.getItems();
            for (int j = 0, size = bucket.size(); j < size; j++) {
                var item = items[j];
                if (item.squaredDistance < min) continue;
                if (item.squaredDistance >= max) break scan;
                var target = item.item;
                if (target == null
                        || target.getClass() != Ref.class
                        || !target.isValid()
                        || target.getStore() != store
                        || store.getComponent(target, type) == null) return true;
            }
        }
        if (PatchCounters.ENABLED) PatchCounters.FLOCK_SENSOR_GATE.countEffect();
        return false;
    }
}
