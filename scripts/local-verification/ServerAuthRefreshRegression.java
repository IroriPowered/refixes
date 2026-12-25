package local.hyinit.verify;

import cc.irori.refixes.early.EarlyOptions;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.Options;
import com.hypixel.hytale.server.core.auth.IAuthCredentialStore;
import com.hypixel.hytale.server.core.auth.IAuthCredentialStore.OAuthTokens;
import com.hypixel.hytale.server.core.auth.ServerAuthManager;
import com.hypixel.hytale.server.core.auth.ServerAuthManager.AuthMode;
import com.hypixel.hytale.server.core.auth.SessionServiceClient;
import com.hypixel.hytale.server.core.auth.oauth.OAuthClient;
import com.sun.net.httpserver.HttpServer;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class ServerAuthRefreshRegression {
    private static final UUID PROFILE = new UUID(1, 2);
    private static final Duration FULL = Duration.ofMinutes(60);
    private static final long BEFORE_EXPIRY = 300;
    private static final long FIRST_RETRY = 30;

    private static final List<String> calls = new CopyOnWriteArrayList<>();
    private static volatile int refreshStatus;
    private static volatile int createStatus;
    private static volatile boolean oauthAccepted;
    private static final StringBuilder wrong = new StringBuilder();

    private ServerAuthRefreshRegression() {}

    private static final class Store implements IAuthCredentialStore {
        volatile OAuthTokens tokens = new OAuthTokens(null, null, null);
        volatile UUID profile;

        @Override
        public void setTokens(OAuthTokens tokens) {
            this.tokens = tokens;
        }

        @Override
        public OAuthTokens getTokens() {
            return tokens;
        }

        @Override
        public void setProfile(UUID uuid) {
            profile = uuid;
        }

        @Override
        public UUID getProfile() {
            return profile;
        }

        @Override
        public void clear() {}
    }

    private static final class RotatingOAuth extends OAuthClient {
        @Override
        public TokenResponse refreshTokens(String refreshToken) {
            calls.add("oauth " + refreshToken);
            return oauthAccepted
                    ? new TokenResponse("rotated-access", "rotated-refresh", null, null, 3600)
                    : new TokenResponse(null, null, null, "invalid_grant", 0);
        }
    }

    public static void run() throws Exception {
        var auth = ServerAuthManager.getInstance();
        var config = HytaleServer.get().getConfig();
        var provider = config.getAuthCredentialStoreProvider();
        String authFileOption = EarlyOptions.EXTERNAL_AUTH_FILE.get();
        Object options = get(null, Options.class, "optionSet");
        List<Object> before = new ArrayList<>();
        String[] fields = {"authMode", "sessionServiceClient", "oauthClient"};
        for (String field : fields) before.add(get(auth, ServerAuthManager.class, field));

        Path authFile = Files.createTempFile("external-auth", ".json");
        HttpServer service = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        service.createContext("/game-session/", exchange -> {
            boolean refresh = exchange.getRequestURI().getPath().endsWith("/refresh");
            String bearer = exchange.getRequestHeaders().getFirst("Authorization").substring("Bearer ".length());
            calls.add((refresh ? "refresh " : "create ") + bearer);
            byte[] body = session(refresh ? "refreshed" : "created", FULL).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(refresh ? refreshStatus : createStatus, body.length);
            try (var out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        service.start();
        try {
            set(auth, "sessionServiceClient",
                    new SessionServiceClient("http://127.0.0.1:" + service.getAddress().getPort()));
            set(auth, "oauthClient", new RotatingOAuth());
            EarlyOptions.EXTERNAL_AUTH_FILE.setSupplier(() -> authFile.toString());

            for (Duration oauth : List.of(Duration.ofMinutes(-10), Duration.ofMinutes(3), Duration.ofHours(8))) {
                Store store = start(auth, AuthMode.EXTERNAL_SESSION, FULL, launcher(oauth), null, authFile);
                check("known session, OAuth expires in " + oauth, auth, FULL.toSeconds() - BEFORE_EXPIRY, "launcher", List.of());
                same("known session, handed over tokens", "launcher-refresh", store.tokens.refreshToken());
            }

            refreshStatus = 200;
            start(auth, AuthMode.EXTERNAL_SESSION, Duration.ofMinutes(4), launcher(Duration.ofHours(8)), null, authFile);
            check("session about to expire", auth, FULL.toSeconds() - BEFORE_EXPIRY, "refreshed", List.of("refresh launcher"));

            start(auth, AuthMode.EXTERNAL_SESSION, null, launcher(Duration.ofHours(8)), null, authFile);
            check("unknown session expiry", auth, FULL.toSeconds() - BEFORE_EXPIRY, "refreshed", List.of("refresh launcher"));

            refreshStatus = 503;
            start(auth, AuthMode.EXTERNAL_SESSION, Duration.ofMinutes(4), launcher(Duration.ofHours(8)), null, authFile);
            check("session service down", auth, FIRST_RETRY, "launcher", List.of("refresh launcher"));

            refreshStatus = 401;
            createStatus = 200;
            start(auth, AuthMode.EXTERNAL_SESSION, Duration.ofMinutes(-1), launcher(Duration.ofHours(8)), null, authFile);
            check("expired session, valid OAuth", auth, FULL.toSeconds() - BEFORE_EXPIRY, "created",
                    List.of("refresh launcher", "create launcher-access"));

            oauthAccepted = true;
            var persisted = new OAuthTokens("persisted-access", "persisted-refresh", Instant.now().minusSeconds(600));
            Store store = start(auth, AuthMode.EXTERNAL_SESSION, Duration.ofMinutes(-1), null, persisted, authFile);
            check("expired session, persisted OAuth to rotate", auth, FULL.toSeconds() - BEFORE_EXPIRY, "created",
                    List.of("refresh launcher", "oauth persisted-refresh", "create rotated-access"));
            same("rotated token in store", "rotated-refresh", store.tokens.refreshToken());
            JsonObject handoff = JsonParser.parseString(Files.readString(authFile)).getAsJsonObject();
            same("rotated token for launcher", "rotated-refresh", text(handoff, "refresh_token"));
            same("new session for launcher", "created", text(handoff, "session_token"));

            oauthAccepted = false;
            store = start(auth, AuthMode.EXTERNAL_SESSION, Duration.ofMinutes(-1), null, persisted, authFile);
            check("everything rejected", auth, -1, "launcher", List.of("refresh launcher", "oauth persisted-refresh"));
            same("rejected token kept", "persisted-refresh", store.tokens.refreshToken());

            store = start(auth, AuthMode.NONE, null, launcher(Duration.ofHours(8)), null, authFile);
            check("OAuth only, no session", auth, -1, null, List.of());
            same("OAuth only, seeded tokens", "launcher-refresh", store.tokens.refreshToken());

            if (!wrong.isEmpty()) throw new AssertionError("wrong external session refresh:" + wrong);
        } finally {
            service.stop(0);
            cancelTimer(auth);
            for (int i = 0; i < fields.length; i++) set(auth, fields[i], before.get(i));
            config.setAuthCredentialStoreProvider(provider);
            EarlyOptions.EXTERNAL_AUTH_FILE.setSupplier(() -> authFileOption);
            SectionBackoffRegression.setDeclared(Options.class, null, "optionSet", options);
            Files.deleteIfExists(authFile);
        }
        System.out.println("[LocalVerify] External session refresh PASS");
    }

    private static String[] launcher(Duration oauth) {
        return new String[] {
            "--oauth-access-token", "launcher-access", "--oauth-refresh-token", "launcher-refresh",
            "--oauth-access-expires", Long.toString(Instant.now().plus(oauth).getEpochSecond()),
            "--profile-uuid", PROFILE.toString()
        };
    }

    private static Store start(ServerAuthManager auth, AuthMode mode, Duration session, String[] args,
            OAuthTokens persisted, Path authFile) throws Exception {
        cancelTimer(auth);
        calls.clear();
        Files.writeString(authFile, "{}");
        Store store = new Store();
        if (persisted != null) {
            store.tokens = persisted;
            store.profile = PROFILE;
        }
        HytaleServer.get().getConfig().setAuthCredentialStoreProvider(() -> store);
        SectionBackoffRegression.setDeclared(
                Options.class, null, "optionSet", Options.PARSER.parse(args == null ? new String[0] : args));
        set(auth, "authMode", mode);

        SessionServiceClient.GameSessionResponse started = null;
        if (mode != AuthMode.NONE) {
            started = new SessionServiceClient.GameSessionResponse();
            started.sessionToken = "launcher";
            if (session != null) started.identityToken = identity(session);
        }
        gameSession(auth).set(started);
        Method schedule = ServerAuthManager.class.getDeclaredMethod("parseAndScheduleRefresh");
        schedule.setAccessible(true);
        schedule.invoke(auth);
        auth.initializeCredentialStore();

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (true) {
            var timer = timer(auth);
            if (settled(auth, timer, authFile)) return store;
            if (System.nanoTime() > deadline) throw new AssertionError("session refresh did not settle: " + calls);
            Thread.sleep(20);
        }
    }

    private static boolean settled(ServerAuthManager auth, ScheduledFuture<?> timer, Path authFile) throws Exception {
        if (timer == null) return true;
        if (timer.isCancelled() || !timer.isDone() && timer.getDelay(TimeUnit.SECONDS) < 5) return false;
        String session = gameSession(auth).get().sessionToken;
        return session.equals("launcher")
                || session.equals(text(JsonParser.parseString(Files.readString(authFile)).getAsJsonObject(), "session_token"));
    }

    private static void check(String name, ServerAuthManager auth, long due, String session, List<String> expectedCalls)
            throws Exception {
        var timer = timer(auth);
        long delay = timer == null || timer.isDone() ? -1 : timer.getDelay(TimeUnit.SECONDS);
        if (due < 0 ? delay >= 0 : Math.abs(delay - due) > 10) {
            wrong.append("\n  ").append(name).append(": timer ").append(delay < 0 ? "none" : delay + "s")
                    .append(", expected ").append(due < 0 ? "none" : due + "s");
        }
        var current = gameSession(auth).get();
        same(name + ": session", session, current == null ? null : current.sessionToken);
        same(name + ": requests", expectedCalls, List.copyOf(calls));
    }

    private static void same(String name, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            wrong.append("\n  ").append(name).append(' ').append(actual).append(", expected ").append(expected);
        }
    }

    private static String text(JsonObject json, String key) {
        return json.has(key) ? json.get(key).getAsString() : null;
    }

    private static String session(String token, Duration lifetime) {
        return "{\"sessionToken\":\"" + token + "\",\"identityToken\":\"" + identity(lifetime) + "\",\"expiresAt\":\""
                + Instant.now().plus(lifetime) + "\"}";
    }

    private static String identity(Duration lifetime) {
        return base64("{\"alg\":\"EdDSA\"}") + "."
                + base64("{\"exp\":" + Instant.now().plus(lifetime).getEpochSecond() + "}") + "." + base64("unsigned");
    }

    private static String base64(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private static void cancelTimer(ServerAuthManager auth) throws Exception {
        var timer = timer(auth);
        if (timer != null) timer.cancel(false);
        set(auth, "refreshTask", null);
        set(auth, "tokenExpiry", null);
    }

    private static ScheduledFuture<?> timer(ServerAuthManager auth) throws Exception {
        return (ScheduledFuture<?>) get(auth, ServerAuthManager.class, "refreshTask");
    }

    @SuppressWarnings("unchecked")
    private static AtomicReference<SessionServiceClient.GameSessionResponse> gameSession(ServerAuthManager auth)
            throws Exception {
        return (AtomicReference<SessionServiceClient.GameSessionResponse>) get(auth, ServerAuthManager.class, "gameSession");
    }

    private static Object get(Object target, Class<?> owner, String name) throws Exception {
        return SectionBackoffRegression.fieldValue(owner, target, name);
    }

    private static void set(ServerAuthManager auth, String name, Object value) throws Exception {
        SectionBackoffRegression.setDeclared(ServerAuthManager.class, auth, name, value);
    }
}
