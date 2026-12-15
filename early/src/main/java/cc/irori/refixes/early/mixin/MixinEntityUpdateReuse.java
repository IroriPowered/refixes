package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.ReusableEntityUpdate;
import cc.irori.refixes.early.util.EntityUpdateReuse;
import com.hypixel.hytale.protocol.ComponentUpdate;
import com.hypixel.hytale.protocol.ComponentUpdateType;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import java.util.EnumSet;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityTrackerSystems.EntityUpdate.class)
public abstract class MixinEntityUpdateReuse implements ReusableEntityUpdate {
    @Shadow
    @Final
    private EnumSet<ComponentUpdateType> removed;

    @Shadow
    @Final
    private List<ComponentUpdate> updates;

    @Override
    public void refixes$reset() {
        removed.clear();
        updates.clear();
    }

    @Inject(method = "toRemovedArray", at = @At("HEAD"), cancellable = true, require = 1)
    private void refixes$sizedRemovedArray(CallbackInfoReturnable<ComponentUpdateType[]> cir) {
        if (!EntityUpdateReuse.ACTIVE) return;
        cir.setReturnValue(removed.isEmpty() ? null : removed.toArray(new ComponentUpdateType[removed.size()]));
    }

    @Inject(method = "toUpdatesArray", at = @At("HEAD"), cancellable = true, require = 1)
    private void refixes$sizedUpdatesArray(CallbackInfoReturnable<ComponentUpdate[]> cir) {
        if (!EntityUpdateReuse.ACTIVE) return;
        cir.setReturnValue(updates.isEmpty() ? null : updates.toArray(new ComponentUpdate[updates.size()]));
    }
}
