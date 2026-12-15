package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.FlocklessNpcs;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.systems.RoleSystems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RoleSystems.RoleActivateSystem.class)
public class MixinFlockSensorGateSpawn {

    @Inject(method = "onEntityAdded", at = @At("HEAD"))
    private void refixes$countFlocklessAgain(
            Ref<EntityStore> ref,
            AddReason reason,
            Store<EntityStore> store,
            CommandBuffer<EntityStore> commandBuffer,
            CallbackInfo ci) {
        FlocklessNpcs.invalidate(store);
    }
}
