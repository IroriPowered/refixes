package local.hyinit.verify.mixin;

import com.hypixel.hytale.server.core.HytaleServer;
import local.hyinit.verify.RestoredSwitchesRegression;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HytaleServer.class)
public abstract class MixinRestoredSwitchesServer {
    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void localVerify$checkRestoredSwitches(CallbackInfo ci) {
        RestoredSwitchesRegression.observeBoot((HytaleServer) (Object) this);
    }
}
