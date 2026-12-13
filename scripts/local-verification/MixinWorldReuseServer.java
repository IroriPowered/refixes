package local.hyinit.verify.mixin;

import com.hypixel.hytale.server.core.HytaleServer;
import local.hyinit.verify.WorldReuseRegression;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HytaleServer.class)
public abstract class MixinWorldReuseServer {
    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void localVerify$checkWorldReuse(CallbackInfo ci) {
        WorldReuseRegression.observeBoot((HytaleServer) (Object) this);
    }
}
