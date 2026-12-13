package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.RefixesOptions;
import cc.irori.refixes.early.util.Logs;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.Options;
import com.hypixel.hytale.server.core.auth.AuthCredentialStoreProvider;
import com.hypixel.hytale.server.core.auth.IAuthCredentialStore;
import com.hypixel.hytale.server.core.auth.ServerAuthManager;
import com.hypixel.hytale.server.core.auth.SessionServiceClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import joptsimple.OptionSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Controls auth store priority and OAuth token support for external auth.
@Mixin(ServerAuthManager.class)
public abstract class MixinServerAuthManager {

    @Shadow
    public abstract ServerAuthManager.AuthMode getAuthMode();

    @Shadow
    public abstract boolean hasSessionToken();

    @Shadow
    public abstract boolean hasIdentityToken();

    @Shadow
    public abstract String getSessionToken();

    @Shadow
    public abstract String getIdentityToken();

    @Shadow
    private AtomicReference<IAuthCredentialStore> credentialStore;

    @Shadow
    private Map<UUID, SessionServiceClient.GameProfile> availableProfiles;

    @Shadow
    private void setExpiryAndScheduleRefresh(Instant expiry) {}

    @Unique
    private static final HytaleLogger refixes$LOGGER = Logs.logger();

    @Unique
    private static final Gson refixes$GSON = new Gson();

    @Unique
    private static final java.util.concurrent.atomic.AtomicBoolean refixes$LEGACY_WARNED =
            new java.util.concurrent.atomic.AtomicBoolean();

    @Inject(method = "initializeCredentialStore", at = @At("HEAD"), cancellable = true)
    private void refixes$initCredentialStoreForExternalSession(CallbackInfo ci) {
        if (getAuthMode() != ServerAuthManager.AuthMode.EXTERNAL_SESSION) {
            return;
        }

        AuthCredentialStoreProvider provider = HytaleServer.get().getConfig().getAuthCredentialStoreProvider();
        credentialStore.set(provider.createStore());
        refixes$LOGGER.atInfo().log(
                "Auth credential store (external session): %s",
                AuthCredentialStoreProvider.CODEC.getIdFor(provider.getClass()));

        IAuthCredentialStore store = credentialStore.get();

        String envAccessToken =
                refixes$readToken(RefixesOptions.OAUTH_ACCESS_TOKEN, "HYTALE_SERVER_OAUTH_ACCESS_TOKEN");
        String envRefreshToken =
                refixes$readToken(RefixesOptions.OAUTH_REFRESH_TOKEN, "HYTALE_SERVER_OAUTH_REFRESH_TOKEN");

        if (envAccessToken != null || envRefreshToken != null) {
            refixes$LOGGER.atInfo().log("Loading fresh tokens from environment variables");
            Instant seededExpiry = refixes$seedOAuthTokensImpl();
            if (seededExpiry != null) {
                try {
                    setExpiryAndScheduleRefresh(seededExpiry);
                    refixes$LOGGER.atInfo().log("Token refresh scheduler started (expires: %s)", seededExpiry);
                } catch (Exception e) {
                    refixes$LOGGER.atWarning().withCause(e).log("Failed to schedule token refresh: %s", e.getMessage());
                }
            }
        } else {
            IAuthCredentialStore.OAuthTokens existingTokens = store != null ? store.getTokens() : null;
            if (existingTokens != null
                    && (existingTokens.accessToken() != null || existingTokens.refreshToken() != null)) {
                Instant expiresAt = existingTokens.accessTokenExpiresAt();
                boolean accessValid =
                        expiresAt != null && expiresAt.isAfter(Instant.now().plusSeconds(60));

                if (accessValid) {
                    refixes$LOGGER.atInfo().log(
                            "Using persisted tokens from credential store (expires: %s)", expiresAt);
                    try {
                        setExpiryAndScheduleRefresh(expiresAt);
                    } catch (Exception e) {
                        refixes$LOGGER.atWarning().withCause(e).log(
                                "Failed to schedule token refresh: %s", e.getMessage());
                    }
                } else if (existingTokens.refreshToken() != null) {
                    refixes$LOGGER.atInfo().log(
                            "Access token expired, but refresh token available. Attempting refresh");
                    if (expiresAt != null) {
                        try {
                            setExpiryAndScheduleRefresh(expiresAt);
                        } catch (Exception e) {
                            refixes$LOGGER.atWarning().withCause(e).log(
                                    "Failed to schedule token refresh: %s", e.getMessage());
                        }
                    }
                } else {
                    refixes$LOGGER.atWarning().log("Stored tokens expired and no refresh token available");
                }
            } else {
                refixes$LOGGER.atWarning().log("No tokens available from environment or storage");
            }
        }

        String profileUuid = refixes$readToken(RefixesOptions.PROFILE_UUID, "HYTALE_PROFILE_UUID");
        UUID uuid = null;
        if (profileUuid != null && !profileUuid.isEmpty()) {
            try {
                uuid = UUID.fromString(profileUuid.trim());
            } catch (IllegalArgumentException e) {
                refixes$LOGGER.atWarning().log("Ignoring invalid profile UUID: %s", profileUuid);
            }
        }
        if (uuid != null) {
            if (store != null && store.getProfile() == null) {
                store.setProfile(uuid);
            }
            String profileName = refixes$readToken(RefixesOptions.PROFILE_NAME, "HYTALE_PROFILE_NAME");
            SessionServiceClient.GameProfile profile = new SessionServiceClient.GameProfile();
            profile.uuid = uuid;
            profile.username = profileName != null ? profileName : uuid.toString();
            availableProfiles.put(uuid, profile);
            refixes$LOGGER.atInfo().log("Profile set from environment: %s (%s)", profile.username, profileUuid);
        }

        ci.cancel();
    }

    @Inject(method = "initializeCredentialStore", at = @At("TAIL"))
    private void refixes$seedOAuthTokens(CallbackInfo ci) {
        IAuthCredentialStore store = credentialStore.get();
        IAuthCredentialStore.OAuthTokens existing = store != null ? store.getTokens() : null;
        if (existing != null && existing.isValid()) {
            if (refixes$hasConfiguredTokens()) {
                refixes$LOGGER.atInfo().log("Credential store already has OAuth tokens; ignoring CLI/env tokens");
            }
            return;
        }
        refixes$seedOAuthTokensImpl();
    }

    @Unique
    private static boolean refixes$hasConfiguredTokens() {
        OptionSet optionSet = Options.getOptionSet();
        if (optionSet != null
                && (optionSet.has(RefixesOptions.OAUTH_ACCESS_TOKEN)
                        || optionSet.has(RefixesOptions.OAUTH_REFRESH_TOKEN))) {
            return true;
        }
        String access = System.getenv("HYTALE_SERVER_OAUTH_ACCESS_TOKEN");
        String refresh = System.getenv("HYTALE_SERVER_OAUTH_REFRESH_TOKEN");
        return (access != null && !access.isEmpty()) || (refresh != null && !refresh.isEmpty());
    }

    @Shadow
    private AtomicReference<SessionServiceClient.GameSessionResponse> gameSession;

    @Shadow
    private SessionServiceClient.GameSessionResponse createGameSession(UUID profileUuid) {
        return null;
    }

    @Shadow
    private Instant getEffectiveExpiry(SessionServiceClient.GameSessionResponse response) {
        return null;
    }

    @Inject(method = "refreshGameSessionViaOAuth", at = @At("HEAD"), cancellable = true)
    private void refixes$allowExternalSessionRefresh(CallbackInfoReturnable<Boolean> cir) {
        if (getAuthMode() != ServerAuthManager.AuthMode.EXTERNAL_SESSION) {
            return;
        }

        UUID currentProfile = credentialStore.get().getProfile();
        if (currentProfile == null) {
            refixes$LOGGER.atWarning().log("No current profile, cannot refresh game session via OAuth");
            cir.setReturnValue(false);
            return;
        }

        SessionServiceClient.GameSessionResponse newSession;
        try {
            newSession = createGameSession(currentProfile);
        } catch (Exception e) {
            refixes$LOGGER.atWarning().withCause(e).log("Game session creation failed: %s", e.getMessage());
            newSession = null;
        }

        if (newSession == null) {
            refixes$LOGGER.atWarning().log("Failed to create new game session via OAuth for external session");
            cir.setReturnValue(false);
            return;
        }

        gameSession.set(newSession);
        Instant effectiveExpiry = getEffectiveExpiry(newSession);
        if (effectiveExpiry != null) {
            setExpiryAndScheduleRefresh(effectiveExpiry);
        }

        refixes$syncTokensToEntrypoint();
        refixes$LOGGER.atInfo().log("Game session refreshed via OAuth for external session");
        cir.setReturnValue(true);
    }

    @Inject(method = "refreshGameSessionViaOAuth", at = @At("RETURN"))
    private void refixes$syncTokensAfterOAuthRefresh(CallbackInfoReturnable<Boolean> cir) {
        if (getAuthMode() == ServerAuthManager.AuthMode.EXTERNAL_SESSION && cir.getReturnValue() == Boolean.TRUE) {
            refixes$syncTokensToEntrypoint();
        }
    }

    @Inject(method = "refreshOAuthTokens(Z)Z", at = @At("RETURN"))
    private void refixes$syncTokensAfterRefresh(boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (getAuthMode() == ServerAuthManager.AuthMode.EXTERNAL_SESSION && cir.getReturnValue() == Boolean.TRUE) {
            refixes$syncTokensToEntrypoint();
        }
    }

    @Inject(method = "refreshGameSession", at = @At("RETURN"), require = 1)
    private void refixes$syncTokensAfterSessionRefresh(
            String currentSessionToken, CallbackInfoReturnable<Boolean> cir) {
        if (getAuthMode() == ServerAuthManager.AuthMode.EXTERNAL_SESSION && cir.getReturnValue() == Boolean.TRUE) {
            refixes$syncTokensToEntrypoint();
        }
    }

    @Unique
    private Instant refixes$seedOAuthTokensImpl() {
        String accessToken = refixes$readToken(RefixesOptions.OAUTH_ACCESS_TOKEN, "HYTALE_SERVER_OAUTH_ACCESS_TOKEN");
        String refreshToken =
                refixes$readToken(RefixesOptions.OAUTH_REFRESH_TOKEN, "HYTALE_SERVER_OAUTH_REFRESH_TOKEN");

        if (accessToken == null && refreshToken == null) {
            return null;
        }

        Instant expiresAt = null;
        OptionSet optionSet = Options.getOptionSet();
        if (optionSet != null && optionSet.has(RefixesOptions.OAUTH_ACCESS_EXPIRES)) {
            expiresAt = Instant.ofEpochSecond(optionSet.valueOf(RefixesOptions.OAUTH_ACCESS_EXPIRES));
            refixes$LOGGER.atInfo().log("OAuth access expiry loaded from CLI");
        } else {
            String expiresStr = System.getenv("HYTALE_SERVER_OAUTH_ACCESS_EXPIRES");
            if (expiresStr != null) {
                try {
                    expiresAt = Instant.ofEpochSecond(Long.parseLong(expiresStr));
                    refixes$LOGGER.atInfo().log("OAuth access expiry loaded from environment");
                } catch (NumberFormatException e) {
                    refixes$LOGGER.atWarning().log("Invalid HYTALE_SERVER_OAUTH_ACCESS_EXPIRES value: %s", expiresStr);
                }
            }
        }

        IAuthCredentialStore store = credentialStore.get();
        if (store != null) {
            store.setTokens(new IAuthCredentialStore.OAuthTokens(accessToken, refreshToken, expiresAt));
            refixes$LOGGER.atInfo().log(
                    "Seeded credential store with OAuth tokens (access: %s, refresh: %s, expires: %s)",
                    accessToken != null ? "present" : "missing",
                    refreshToken != null ? "present" : "missing",
                    expiresAt != null ? expiresAt.toString() : "not set");
        }

        return expiresAt;
    }

    @Unique
    private static String refixes$readToken(joptsimple.OptionSpec<String> cliOption, String envVar) {
        OptionSet optionSet = Options.getOptionSet();
        if (optionSet != null && optionSet.has(cliOption)) {
            String value = optionSet.valueOf(cliOption);
            refixes$LOGGER.atInfo().log("Token loaded from CLI: %s", cliOption.toString());
            return value;
        }
        String envValue = System.getenv(envVar);
        if (envValue != null && !envValue.isEmpty()) {
            refixes$LOGGER.atInfo().log("Token loaded from environment: %s", envVar);
            return envValue;
        }
        return null;
    }

    @Unique
    private void refixes$syncTokensToEntrypoint() {
        try {
            IAuthCredentialStore store = credentialStore.get();
            if (store == null) {
                return;
            }

            IAuthCredentialStore.OAuthTokens tokens = store.getTokens();
            if (tokens == null) {
                return;
            }

            String configured = EarlyOptions.EXTERNAL_AUTH_FILE.get();
            if (configured == null || configured.isBlank()) {
                Path legacy = Paths.get("..", ".hytale-auth.json");
                if (refixes$LEGACY_WARNED.compareAndSet(false, true) && Files.exists(legacy)) {
                    refixes$LOGGER.atWarning().log(
                            "Refreshed tokens are no longer written to %s. Set Early.ExternalAuthFile in"
                                    + " mods/IroriPowered_Refixes/config.json to that path if your launcher reads it.",
                            legacy.toAbsolutePath().normalize());
                }
                return;
            }
            Path authFile = Paths.get(configured);
            if (!Files.exists(authFile)) {
                refixes$LOGGER.atWarning().log("Auth file not found: %s", authFile);
                return;
            }

            String content = Files.readString(authFile);
            JsonObject json = refixes$GSON.fromJson(content, JsonObject.class);

            if (tokens.accessToken() != null) {
                json.addProperty("access_token", tokens.accessToken());
            }
            if (tokens.refreshToken() != null) {
                json.addProperty("refresh_token", tokens.refreshToken());
            }
            if (tokens.accessTokenExpiresAt() != null) {
                json.addProperty("access_expires", tokens.accessTokenExpiresAt().getEpochSecond());
            }

            String sessionToken = getSessionToken();
            if (sessionToken != null && !sessionToken.isEmpty()) {
                json.addProperty("session_token", sessionToken);
            }

            String identityToken = getIdentityToken();
            if (identityToken != null && !identityToken.isEmpty()) {
                json.addProperty("identity_token", identityToken);
            }

            SessionServiceClient.GameSessionResponse session = gameSession.get();
            if (session != null && session.expiresAt != null) {
                try {
                    Instant expiresAt = Instant.parse(session.expiresAt);
                    json.addProperty("session_expires", expiresAt.getEpochSecond());
                } catch (Exception e) {
                    refixes$LOGGER.atWarning().withCause(e).log("Failed to parse session expiry: %s", e.getMessage());
                }
            }

            UUID profileUuid = store.getProfile();
            if (profileUuid != null) {
                json.addProperty("profile_uuid", profileUuid.toString());
                SessionServiceClient.GameProfile profile = availableProfiles.get(profileUuid);
                if (profile != null && profile.username != null) {
                    json.addProperty("profile_name", profile.username);
                }
            }

            refixes$writeAtomically(authFile, refixes$GSON.toJson(json));
            refixes$LOGGER.atInfo().log("Synced OAuth tokens to external auth file");
        } catch (Exception e) {
            refixes$LOGGER.atWarning().withCause(e).log(
                    "Failed to sync tokens to external auth file: %s", e.getMessage());
        }
    }

    @Unique
    private static void refixes$writeAtomically(Path target, String content) throws java.io.IOException {
        Path real = target.toRealPath();
        Path temporary =
                Files.createTempFile(real.getParent(), real.getFileName().toString(), ".tmp");
        try {
            PosixFileAttributeView view = Files.getFileAttributeView(temporary, PosixFileAttributeView.class);
            if (view != null) {
                view.setPermissions(PosixFilePermissions.fromString("rw-------"));
            }
            Files.writeString(temporary, content);
            try {
                Files.move(temporary, real, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temporary, real, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
