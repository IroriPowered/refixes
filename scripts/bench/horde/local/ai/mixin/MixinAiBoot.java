package local.ai.mixin;

import com.hypixel.hytale.server.core.HytaleServer;
import local.ai.Driver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HytaleServer.class)
public abstract class MixinAiBoot {
    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void ai$booted(CallbackInfo ci) {
        Driver.start((HytaleServer) (Object) this);
    }
}
