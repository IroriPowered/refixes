package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.CombatClock;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.damage.DamageDataComponent;
import com.hypixel.hytale.server.core.modules.time.TimeResource;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.time.Instant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

// Players change worlds through PlayerRef, not TeleportSystems.MoveSystem, so their combat clock is rebased here.
@Mixin(PlayerRef.class)
public class MixinPlayerRefCombatClock {

    @Unique
    private Instant refixes$removedFromStoreAt;

    @WrapOperation(
            method = "removeFromStore",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/component/Store;removeEntity(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/component/RemoveReason;)Lcom/hypixel/hytale/component/Holder;"),
            require = 1,
            allow = 1)
    private Holder<EntityStore> refixes$recordSourceClock(
            Store<EntityStore> store,
            Ref<EntityStore> ref,
            RemoveReason reason,
            Operation<Holder<EntityStore>> original) {
        refixes$removedFromStoreAt =
                store.getResource(TimeResource.getResourceType()).getNow();
        return original.call(store, ref, reason);
    }

    @WrapOperation(
            method = "addToStore",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/component/Store;addEntity(Lcom/hypixel/hytale/component/Holder;Lcom/hypixel/hytale/component/AddReason;)Lcom/hypixel/hytale/component/Ref;"),
            require = 1,
            allow = 1)
    private Ref<EntityStore> refixes$rebaseOnTargetClock(
            Store<EntityStore> store,
            Holder<EntityStore> holder,
            AddReason reason,
            Operation<Ref<EntityStore>> original) {
        Instant removedAt = refixes$removedFromStoreAt;
        refixes$removedFromStoreAt = null;
        if (removedAt != null) {
            DamageDataComponent data = holder.getComponent(DamageDataComponent.getComponentType());
            if (data != null) {
                CombatClock.rebase(
                        data,
                        removedAt,
                        store.getResource(TimeResource.getResourceType()).getNow());
            }
        }
        return original.call(store, holder, reason);
    }
}
