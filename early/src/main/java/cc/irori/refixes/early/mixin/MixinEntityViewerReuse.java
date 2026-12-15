package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.EntityUpdateRecycler;
import cc.irori.refixes.early.duck.ReusableEntityUpdate;
import cc.irori.refixes.early.util.EntityUpdateReuse;
import cc.irori.refixes.early.util.PatchCounters;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.ComponentUpdate;
import com.hypixel.hytale.protocol.ComponentUpdateType;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems.EntityViewer;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityTrackerSystems.EntityViewer.class)
public abstract class MixinEntityViewerReuse implements EntityUpdateRecycler {
    @Shadow
    public Map<Ref<EntityStore>, EntityTrackerSystems.EntityUpdate> updates;

    @Unique
    private ArrayDeque<EntityTrackerSystems.EntityUpdate> refixes$pool;

    @Unique
    private EntityUpdateReuse.Handoff refixes$handoff;

    @Override
    public EntityUpdateReuse.Handoff refixes$handoff() {
        return refixes$handoff;
    }

    @Inject(method = "<init>*", at = @At("RETURN"), require = 2, allow = 2)
    private void refixes$plainUpdateMap(CallbackInfo ci) {
        if (!EntityUpdateReuse.ACTIVE) return;
        refixes$handoff = new EntityUpdateReuse.Handoff();
        refixes$pool = new ArrayDeque<>();
        updates = new Reference2ObjectOpenHashMap<>(updates);
    }

    @WrapOperation(
            method =
                    "<init>(Lcom/hypixel/hytale/server/core/modules/entity/tracker/EntityTrackerSystems$EntityViewer;)V",
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lcom/hypixel/hytale/server/core/modules/entity/tracker/EntityTrackerSystems$EntityViewer;updates:Ljava/util/Map;",
                            opcode = 180,
                            ordinal = 0),
            require = 1,
            allow = 1)
    private Map<?, ?> refixes$drainBeforeCopy(EntityViewer other, Operation<Map<?, ?>> original) {
        if (EntityUpdateReuse.ACTIVE)
            ((EntityUpdateRecycler) (Object) other).refixes$handoff().drain(other);
        return original.call(other);
    }

    @Inject(method = "queueUpdate", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void refixes$parkUpdate(Ref<EntityStore> ref, ComponentUpdate update, CallbackInfo ci) {
        if (!EntityUpdateReuse.ACTIVE || refixes$handoff.onThread(ref)) return;
        refixes$handoff.park(ref, Objects.requireNonNull(update), null);
        ci.cancel();
    }

    @Inject(method = "queueRemove", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void refixes$parkRemove(Ref<EntityStore> ref, ComponentUpdateType type, CallbackInfo ci) {
        if (!EntityUpdateReuse.ACTIVE || refixes$handoff.onThread(ref)) return;
        refixes$handoff.park(ref, null, Objects.requireNonNull(type));
        ci.cancel();
    }

    @Inject(method = "forgetVisible", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$forgetPending(CallbackInfo ci) {
        if (EntityUpdateReuse.ACTIVE) refixes$handoff.clear();
    }

    @WrapOperation(
            method = {"queueUpdate", "queueRemove"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"),
            require = 2,
            allow = 2)
    private Object refixes$pooledUpdate(
            Map<Object, Object> map, Object ref, Function<Object, Object> factory, Operation<Object> original) {
        if (!EntityUpdateReuse.ACTIVE) return original.call(map, ref, factory);
        if (PatchCounters.ENABLED) PatchCounters.ENTITY_UPDATE_REUSE.countReached();
        Object update = map.get(ref);
        if (update != null) return update;
        update = refixes$pool.pollLast();
        if (update == null) {
            update = factory.apply(ref);
        } else if (PatchCounters.ENABLED) {
            PatchCounters.ENTITY_UPDATE_REUSE.countEffect();
        }
        map.put(ref, update);
        return update;
    }

    @Override
    public void refixes$recycleUpdates() {
        for (EntityTrackerSystems.EntityUpdate update : updates.values()) {
            if (refixes$pool.size() >= EntityUpdateReuse.POOL_LIMIT) break;
            ((ReusableEntityUpdate) update).refixes$reset();
            refixes$pool.addLast(update);
        }
        updates.clear();
    }

    @Mixin(EntityTrackerSystems.UnbindEntityViewer.class)
    public abstract static class EntityBinding {
        @Inject(method = "onEntityAdded", at = @At("HEAD"), require = 1, allow = 1)
        private void refixes$bindViewer(
                Ref<EntityStore> ref,
                AddReason reason,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                CallbackInfo ci) {
            if (!EntityUpdateReuse.ACTIVE) return;
            var viewer = buffer.getComponent(ref, EntityViewer.getComponentType());
            if (viewer != null)
                ((EntityUpdateRecycler) (Object) viewer).refixes$handoff().bind(store);
        }

        @Inject(method = "onEntityRemove", at = @At("RETURN"), require = 1, allow = 1)
        private void refixes$unbindViewer(
                Ref<EntityStore> ref,
                RemoveReason reason,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                CallbackInfo ci) {
            if (!EntityUpdateReuse.ACTIVE) return;
            var viewer = buffer.getComponent(ref, EntityViewer.getComponentType());
            if (viewer != null)
                ((EntityUpdateRecycler) (Object) viewer).refixes$handoff().bind(null);
        }
    }

    @Mixin(EntityTrackerSystems.DetachEntityViewer.class)
    public abstract static class ComponentBinding {
        @Inject(
                method =
                        "onComponentAdded(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/core/modules/entity/tracker/EntityTrackerSystems$EntityViewer;Lcom/hypixel/hytale/component/Store;Lcom/hypixel/hytale/component/CommandBuffer;)V",
                at = @At("HEAD"),
                require = 1,
                allow = 1)
        private void refixes$bindComponent(
                Ref<EntityStore> ref,
                EntityViewer viewer,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                CallbackInfo ci) {
            if (EntityUpdateReuse.ACTIVE)
                ((EntityUpdateRecycler) (Object) viewer).refixes$handoff().bind(store);
        }

        @Inject(
                method =
                        "onComponentSet(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/core/modules/entity/tracker/EntityTrackerSystems$EntityViewer;Lcom/hypixel/hytale/server/core/modules/entity/tracker/EntityTrackerSystems$EntityViewer;Lcom/hypixel/hytale/component/Store;Lcom/hypixel/hytale/component/CommandBuffer;)V",
                at = @At("RETURN"),
                require = 1,
                allow = 1)
        private void refixes$replaceComponent(
                Ref<EntityStore> ref,
                EntityViewer previous,
                EntityViewer viewer,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                CallbackInfo ci) {
            if (!EntityUpdateReuse.ACTIVE || previous == viewer) return;
            if (previous != null)
                ((EntityUpdateRecycler) (Object) previous).refixes$handoff().bind(null);
            ((EntityUpdateRecycler) (Object) viewer).refixes$handoff().bind(store);
        }

        @Inject(
                method =
                        "onComponentRemoved(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/core/modules/entity/tracker/EntityTrackerSystems$EntityViewer;Lcom/hypixel/hytale/component/Store;Lcom/hypixel/hytale/component/CommandBuffer;)V",
                at = @At("RETURN"),
                require = 1,
                allow = 1)
        private void refixes$unbindComponent(
                Ref<EntityStore> ref,
                EntityViewer viewer,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                CallbackInfo ci) {
            if (EntityUpdateReuse.ACTIVE)
                ((EntityUpdateRecycler) (Object) viewer).refixes$handoff().bind(null);
        }
    }
}
