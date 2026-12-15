package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.FlocklessNpcs;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.flock.FlockMembership;
import com.hypixel.hytale.server.flock.FlockMembershipSystems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlockMembershipSystems.RefChange.class)
public class MixinFlockSensorGateLeave {

    @Inject(
            method =
                    "onComponentRemoved(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/flock/FlockMembership;Lcom/hypixel/hytale/component/Store;Lcom/hypixel/hytale/component/CommandBuffer;)V",
            at = @At("HEAD"))
    private void refixes$countFlocklessAgain(
            Ref<EntityStore> ref,
            FlockMembership component,
            Store<EntityStore> store,
            CommandBuffer<EntityStore> commandBuffer,
            CallbackInfo ci) {
        FlocklessNpcs.invalidate(store);
    }
}
