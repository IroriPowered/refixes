package local.hyinit.verify;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.server.core.util.Config;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class ConfigGetRaceRegression {
    private static final CountDownLatch DECODE = new CountDownLatch(1);
    private static volatile boolean holdDecode;
    private static volatile Config<?> armed;
    private static volatile Thread reader;
    private static volatile CompletableFuture<?> published;

    private ConfigGetRaceRegression() {}

    public static final class Settings {}

    public static void run() throws Exception {
        Path directory = Files.createTempDirectory("config-get-race");
        Files.writeString(directory.resolve("race.json"), "{}");
        Config<Settings> config = new Config<>(directory, "race", BuilderCodec.builder(Settings.class, () -> {
                    if (holdDecode) await(DECODE);
                    return new Settings();
                })
                .build());
        config.load().join();
        holdDecode = true;
        armed = config;
        reader = Thread.currentThread();
        Settings value;
        try {
            value = config.get();
        } catch (NullPointerException failure) {
            throw new AssertionError("Config.get() read a reload that finished between its two loadingConfig reads", failure);
        } finally {
            armed = null;
            reader = null;
            DECODE.countDown();
        }
        if (value == null) throw new AssertionError("Config.get() returned null");
        config.load().get(10, TimeUnit.SECONDS);
        System.out.println("[LocalVerify] Config get/load race regression PASS");
    }

    public static void beforePendingCheck(Config<?> config) {
        if (config != armed || Thread.currentThread() != reader) return;
        armed = null;
        CompletableFuture<CompletableFuture<?>> load = CompletableFuture.supplyAsync(
                config::load, task -> Thread.ofPlatform().daemon().start(task));
        try {
            published = load.get(500, TimeUnit.MILLISECONDS);
        } catch (TimeoutException blockedByGet) {
            return;
        } catch (Exception failure) {
            throw new AssertionError("Concurrent Config.load() failed", failure);
        }
    }

    public static void beforePendingJoin(Config<?> config) {
        CompletableFuture<?> pending = published;
        if (pending == null || Thread.currentThread() != reader) return;
        published = null;
        DECODE.countDown();
        try {
            pending.get(10, TimeUnit.SECONDS);
        } catch (Exception failure) {
            throw new AssertionError("Concurrent Config.load() failed", failure);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("Config decode was never released");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }
}
