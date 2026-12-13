package local.ai.mixin;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.role.Role;
import local.ai.Stats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Role.class)
public abstract class MixinAiAggRoleTick {
    @Inject(method = "tick(Lcom/hypixel/hytale/component/Ref;FLcom/hypixel/hytale/component/Store;)V", at = @At("HEAD"), require = 1)
    private void ai$aggTick(Ref<EntityStore> ref, float dt, Store<EntityStore> store, CallbackInfo ci) {
        if (Stats.aggregate) {
            Stats.aggRoleTicks.increment();
            Stats.aggRoleDt.add(dt);
        }
    }
}
