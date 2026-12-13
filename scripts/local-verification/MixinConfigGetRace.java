package local.hyinit.verify.mixin;

import com.hypixel.hytale.server.core.util.Config;
import local.hyinit.verify.ConfigGetRaceRegression;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Config.class)
public abstract class MixinConfigGetRace {
    @Inject(
            method = "get",
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lcom/hypixel/hytale/server/core/util/Config;loadingConfig:Ljava/util/concurrent/CompletableFuture;",
                            opcode = Opcodes.GETFIELD,
                            ordinal = 1),
            require = 1)
    private void localVerify$beforePendingCheck(CallbackInfoReturnable<Object> cir) {
        ConfigGetRaceRegression.beforePendingCheck((Config<?>) (Object) this);
    }

    @Inject(
            method = "get",
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lcom/hypixel/hytale/server/core/util/Config;loadingConfig:Ljava/util/concurrent/CompletableFuture;",
                            opcode = Opcodes.GETFIELD,
                            ordinal = 2),
            require = 1)
    private void localVerify$beforePendingJoin(CallbackInfoReturnable<Object> cir) {
        ConfigGetRaceRegression.beforePendingJoin((Config<?>) (Object) this);
    }
}
