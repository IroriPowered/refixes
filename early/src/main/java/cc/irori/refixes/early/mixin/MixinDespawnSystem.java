package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.Logs;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.modules.entity.DespawnComponent;
import com.hypixel.hytale.server.core.modules.entity.DespawnSystem;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nonnull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DespawnSystem.class)
public class MixinDespawnSystem {

    @Unique
    private static final HytaleLogger refixes$LOGGER = Logs.logger();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void refixes$guardNullDespawn(
            float dt,
            int index,
            @Nonnull ArchetypeChunk<EntityStore> archetypeChunk,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer,
            CallbackInfo ci) {
        DespawnComponent despawn = archetypeChunk.getComponent(index, DespawnComponent.getComponentType());
        if (despawn == null || despawn.getDespawn() == null) {
            refixes$LOGGER.atWarning().atMostEvery(1, TimeUnit.MINUTES).log(
                    "An entity in world %s is marked to despawn but has no despawn time, so it will not despawn."
                            + " Its saved data or the mod that created it is missing the despawn time.",
                    store.getExternalData().getWorld().getName());
            ci.cancel();
        }
    }
}
