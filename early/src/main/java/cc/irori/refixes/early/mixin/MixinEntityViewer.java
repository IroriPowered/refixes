package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.Logs;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.ComponentUpdate;
import com.hypixel.hytale.protocol.ComponentUpdateType;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nonnull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Fixes "Entity is not visible!" crash in EntityViewer.queueUpdate/queueRemove.

@Mixin(EntityTrackerSystems.EntityViewer.class)
public abstract class MixinEntityViewer {

    @Unique
    private static final HytaleLogger refixes$LOGGER = Logs.logger();

    @Shadow
    public Set<Ref<EntityStore>> visible;

    @Inject(method = "queueUpdate", at = @At("HEAD"), cancellable = true)
    private void refixes$fixInvisibleUpdate(
            @Nonnull Ref<EntityStore> ref, @Nonnull ComponentUpdate update, CallbackInfo ci) {
        if (!this.visible.contains(ref)) {
            refixes$LOGGER.atWarning().atMostEvery(1, TimeUnit.MINUTES).log(
                    "Dropped a %s update for an entity this player cannot see; the player gets the current state"
                            + " once the entity comes into view. Frequent repeats point to a mod sending updates"
                            + " to players who do not see the entity.",
                    update.getClass().getSimpleName());
            ci.cancel();
        }
    }

    @Inject(method = "queueRemove", at = @At("HEAD"), cancellable = true)
    private void refixes$fixInvisibleRemove(
            @Nonnull Ref<EntityStore> ref, @Nonnull ComponentUpdateType type, CallbackInfo ci) {
        if (!this.visible.contains(ref)) {
            refixes$LOGGER.atWarning().atMostEvery(1, TimeUnit.MINUTES).log(
                    "Dropped a %s removal for an entity this player cannot see; the player gets the current state"
                            + " once the entity comes into view. Frequent repeats point to a mod sending updates"
                            + " to players who do not see the entity.",
                    type);
            ci.cancel();
        }
    }
}
