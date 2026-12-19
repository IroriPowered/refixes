package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.duck.AdaptiveWorld;
import cc.irori.refixes.early.util.AdaptivePacing;
import com.hypixel.hytale.server.core.universe.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public abstract class MixinAdaptiveWorld implements AdaptiveWorld {
    @Unique
    private AdaptivePacing.WorldLimit refixes$limit;

    @Unique
    private long refixes$lastBusyNs;

    @Override
    public int refixes$adaptiveWorldLimit() {
        return refixes$limit == null ? 0 : refixes$limit.limit();
    }

    @Override
    public long refixes$adaptiveLastBusyNs() {
        return refixes$lastBusyNs;
    }

    @Inject(method = "tick", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$beginAdaptiveTick(float dt, CallbackInfo ci) {
        if (refixes$limit == null) {
            var bounds = EarlyOptions.adaptiveBounds();
            if (bounds == null) return;
            refixes$limit = new AdaptivePacing.WorldLimit(bounds);
        }
        refixes$lastBusyNs =
                ((World) (Object) this).getBufferedTickLengthMetricSet().getLastValue();
        refixes$limit.update(refixes$lastBusyNs);
    }
}
