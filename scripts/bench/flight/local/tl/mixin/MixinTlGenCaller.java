package local.tl.mixin;

import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import local.tl.Gen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkGrid.class)
public abstract class MixinTlGenCaller {
    @Inject(method = "generateColumnHolder", at = @At("HEAD"), require = 1)
    private void tl$gen(CallbackInfoReturnable<?> cir) {
        Gen.record();
    }
}
