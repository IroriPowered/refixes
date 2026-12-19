package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.modules.entity.item.ItemSystems;
import com.hypixel.hytale.server.core.modules.physics.component.PhysicsValues;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@IfHytale("<0.9.0-0")
@Mixin(ItemSystems.EnsureRequiredComponents.class)
public abstract class MixinItemPhysicsValues {

    @Inject(
            method = "onEntityAdd",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/component/Holder;ensureComponent(Lcom/hypixel/hytale/component/ComponentType;)V",
                            shift = At.Shift.AFTER),
            require = 1,
            allow = 1)
    private void refixes$ensurePhysicsValues(
            Holder<EntityStore> holder, AddReason reason, Store<EntityStore> store, CallbackInfo ci) {
        holder.ensureComponent(PhysicsValues.getComponentType());
    }
}
