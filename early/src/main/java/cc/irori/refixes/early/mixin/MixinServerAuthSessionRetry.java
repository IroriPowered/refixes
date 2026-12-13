package cc.irori.refixes.early.mixin;

import com.hypixel.hytale.server.core.auth.IAuthCredentialStore;
import com.hypixel.hytale.server.core.auth.ServerAuthManager;
import java.util.concurrent.atomic.AtomicReference;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ServerAuthManager.class)
public abstract class MixinServerAuthSessionRetry {

    @Shadow
    private AtomicReference<IAuthCredentialStore> credentialStore;

    @ModifyArg(
            method = "createGameSession",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/auth/SessionServiceClient;createGameSession(Ljava/lang/String;Ljava/util/UUID;)Lcom/hypixel/hytale/server/core/auth/SessionServiceClient$GameSessionResponse;",
                            ordinal = 1),
            index = 0,
            require = 1)
    private String refixes$useRefreshedAccessToken(String accessToken) {
        return credentialStore.get().getTokens().accessToken();
    }
}
