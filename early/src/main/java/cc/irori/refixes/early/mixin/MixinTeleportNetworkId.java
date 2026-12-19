package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.modules.entity.teleport.TeleportSystems;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(TeleportSystems.MoveSystem.class)
public abstract class MixinTeleportNetworkId {

    @WrapOperation(
            method = "lambda$onComponentAdded$1",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/component/Store;addEntity(Lcom/hypixel/hytale/component/Holder;Lcom/hypixel/hytale/component/AddReason;)Lcom/hypixel/hytale/component/Ref;"),
            require = 1,
            allow = 1)
    private static Ref<EntityStore> refixes$takeTargetNetworkId(
            Store<EntityStore> target,
            Holder<EntityStore> holder,
            AddReason reason,
            Operation<Ref<EntityStore>> original) {
        if (holder.getComponent(NetworkId.getComponentType()) != null) {
            holder.putComponent(
                    NetworkId.getComponentType(),
                    new NetworkId(target.getExternalData().takeNextNetworkId()));
        }
        return original.call(target, holder, reason);
    }
}
