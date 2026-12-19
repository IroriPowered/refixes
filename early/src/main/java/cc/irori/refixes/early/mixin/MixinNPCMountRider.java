package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.builtin.mounts.NPCMountComponent;
import com.hypixel.hytale.builtin.mounts.NPCMountSystems;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.modules.entity.component.BreathingComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@IfHytale("<0.9.0-0")
@Mixin(NPCMountSystems.OnAdd.class)
public abstract class MixinNPCMountRider {
    @Shadow
    @Final
    private ComponentType<EntityStore, NPCMountComponent> mountComponentType;

    @Shadow
    private void resetOriginalRoleMount(
            Ref<EntityStore> ref,
            Store<EntityStore> store,
            CommandBuffer<EntityStore> commandBuffer,
            NPCMountComponent mountComponent) {}

    @Inject(method = "onEntityAdded", at = @At("HEAD"), cancellable = true, require = 1)
    private void refixes$resetWithoutRiderHere(
            Ref<EntityStore> ref,
            AddReason reason,
            Store<EntityStore> store,
            CommandBuffer<EntityStore> commandBuffer,
            CallbackInfo ci) {
        NPCMountComponent mountComponent = store.getComponent(ref, mountComponentType);
        PlayerRef playerRef = mountComponent.getOwnerPlayerRef();
        if (playerRef == null) {
            return;
        }
        Ref<EntityStore> riderRef = playerRef.getReference();
        if (riderRef == null || riderRef.getStore() != store) {
            resetOriginalRoleMount(ref, store, commandBuffer, mountComponent);
            ci.cancel();
        }
    }

    @WrapOperation(
            method = "resetOriginalRoleMount",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/builtin/mounts/MountPlugin;requestOriginalRole(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/npc/components/NPCComponent;Lcom/hypixel/hytale/builtin/mounts/NPCMountComponent;Lcom/hypixel/hytale/component/ComponentAccessor;)V"),
            require = 1,
            allow = 1)
    private void refixes$clearRider(
            Ref<EntityStore> ref,
            NPCComponent npcComponent,
            NPCMountComponent mountComponent,
            ComponentAccessor<EntityStore> store,
            Operation<Void> original) {
        original.call(ref, npcComponent, mountComponent, store);
        mountComponent.setOwnerPlayerRef(null);
        BreathingComponent breathingComponent = store.getComponent(ref, BreathingComponent.getComponentType());
        if (breathingComponent != null) {
            breathingComponent.setBreathingSourceRef(null);
        }
    }
}
