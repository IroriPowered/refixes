package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.EntityUpdateRecycler;
import cc.irori.refixes.early.util.EntityUpdateReuse;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityTrackerSystems.SendPackets.class)
public class MixinSendPacketsReuse {
    @Inject(
            method = "tick",
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lcom/hypixel/hytale/server/core/modules/entity/tracker/EntityTrackerSystems$EntityViewer;updates:Ljava/util/Map;",
                            opcode = 180,
                            ordinal = 0),
            require = 1,
            allow = 1)
    private void refixes$drainUpdates(CallbackInfo ci, @Local EntityTrackerSystems.EntityViewer viewer) {
        if (EntityUpdateReuse.ACTIVE)
            ((EntityUpdateRecycler) (Object) viewer).refixes$handoff().drain(viewer);
    }

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;clear()V"),
            require = 1,
            allow = 1)
    private void refixes$recycleUpdates(
            Map<?, ?> updates, Operation<Void> original, @Local EntityTrackerSystems.EntityViewer viewer) {
        if (EntityUpdateReuse.ACTIVE && viewer.updates == updates) {
            ((EntityUpdateRecycler) (Object) viewer).refixes$recycleUpdates();
        } else {
            original.call(updates);
        }
    }
}
