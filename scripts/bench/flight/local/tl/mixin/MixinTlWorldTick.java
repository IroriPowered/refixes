package local.tl.mixin;

import com.hypixel.hytale.server.core.universe.world.World;
import local.tl.Stats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public abstract class MixinTlWorldTick {
    @Inject(method = "tick(F)V", at = @At("HEAD"), require = 1)
    private void tl$head(float dt, CallbackInfo ci) {
        if ("default".equals(((World) (Object) this).getName())) Stats.head();
    }

    @Inject(method = "tick(F)V", at = @At("RETURN"), require = 1)
    private void tl$ret(float dt, CallbackInfo ci) {
        if ("default".equals(((World) (Object) this).getName())) Stats.ret();
    }
}
