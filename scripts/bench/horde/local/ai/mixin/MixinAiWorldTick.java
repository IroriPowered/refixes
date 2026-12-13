package local.ai.mixin;

import com.hypixel.hytale.server.core.universe.world.World;
import local.ai.Stats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public abstract class MixinAiWorldTick {
    @Inject(method = "tick(F)V", at = @At("HEAD"), require = 1)
    private void ai$head(float dt, CallbackInfo ci) {
        World w = (World) (Object) this;
        if ("default".equals(w.getName())) {
            Stats.worldTick++;
            Stats.tickStart = System.nanoTime();
            if (Stats.aggregate) Stats.worldDt.add(dt);
        }
    }

    @Inject(method = "tick(F)V", at = @At("RETURN"), require = 1)
    private void ai$ret(float dt, CallbackInfo ci) {
        World w = (World) (Object) this;
        if ("default".equals(w.getName()) && Stats.tickStart != 0) {
            long end = System.nanoTime();
            long tn = end - Stats.tickStart;
            if (Stats.aggregate && Stats.ttN < Stats.TT_CAP) {
                Stats.ttStart[Stats.ttN] = Stats.tickStart;
                Stats.ttEnd[Stats.ttN++] = end;
            }
            Stats.tickNanos.addAndGet(tn);
            if (Stats.aggregate) {
                Stats.maxTickNanos.accumulateAndGet(tn, Math::max);
                if (tn > 33_333_333L && Stats.SLOW.size() < 200) Stats.SLOW.add(Stats.worldTick + ":" + (tn / 100_000) / 10.0);
            }
            Stats.ticks.incrementAndGet();
        }
    }
}
