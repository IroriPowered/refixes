package local.hyinit.verify.mixin;

import com.hypixel.hytale.server.core.util.thread.TickingThread;
import local.hyinit.verify.WorldReuseRegression;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TickingThread.class)
public abstract class MixinWorldReuseShutdownHook {
    @Inject(method = "runShutdownHook", at = @At("RETURN"), require = 1)
    private void localVerify$holdStoppedWorldThread(CallbackInfo ci) {
        WorldReuseRegression.shutdownHookReturned(this);
    }
}
