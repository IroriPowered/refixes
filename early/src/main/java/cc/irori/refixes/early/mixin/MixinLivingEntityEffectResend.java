package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.EffectRefreshScheduler;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.modules.entity.livingentity.LivingEntityEffectSystem;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityEffectSystem.class)
public class MixinLivingEntityEffectResend {
    @Inject(
            method =
                    "tick(FILcom/hypixel/hytale/component/ArchetypeChunk;Lcom/hypixel/hytale/component/Store;Lcom/hypixel/hytale/component/CommandBuffer;)V",
            at = @At("RETURN"),
            require = 1)
    private void refixes$resendHeldTimers(
            float dt,
            int index,
            ArchetypeChunk<EntityStore> archetypeChunk,
            Store<EntityStore> store,
            CommandBuffer<EntityStore> commandBuffer,
            CallbackInfo ci) {
        EffectControllerComponent controller =
                archetypeChunk.getComponent(index, EffectControllerComponent.getComponentType());
        if (controller instanceof EffectRefreshScheduler scheduler) {
            scheduler.refixes$resendBeforeViewersExpire(
                    dt, store.getExternalData().getWorld());
        }
    }
}
