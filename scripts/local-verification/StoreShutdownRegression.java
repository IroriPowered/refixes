package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.mixin.MixinStoreShutdown;
import cc.irori.refixes.early.mixin.MixinWorldShutdown;
import cc.irori.refixes.early.util.RetiredWorlds;
import cc.irori.refixes.early.util.WorldPolicySaveJoin;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.universe.world.World;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class StoreShutdownRegression {
    private static Object await(CompletableFuture<?> future) throws Exception {
        Method method = MixinStoreShutdown.class.getDeclaredMethod("refixes$joinWithTimeout", CompletableFuture.class);
        method.setAccessible(true);
        try {
            return method.invoke(new MixinStoreShutdown(), future);
        } catch (InvocationTargetException failure) {
            if (failure.getCause() instanceof Exception exception) throw exception;
            if (failure.getCause() instanceof Error error) throw error;
            throw new AssertionError(failure.getCause());
        }
    }

    private static void serverShuttingDown(boolean shuttingDown) throws Exception {
        Field instance = HytaleServer.class.getDeclaredField("instance");
        instance.setAccessible(true);
        if (instance.get(null) == null) {
            Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            Object unsafe = unsafeField.get(null);
            Object server = unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, HytaleServer.class);
            Field shutdown = HytaleServer.class.getDeclaredField("shutdown");
            shutdown.setAccessible(true);
            shutdown.set(server, new AtomicReference<ShutdownReason>());
            instance.set(null, server);
        }
        Field shutdown = HytaleServer.class.getDeclaredField("shutdown");
        shutdown.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<ShutdownReason> reason = (AtomicReference<ShutdownReason>) shutdown.get(HytaleServer.get());
        reason.set(shuttingDown ? ShutdownReason.SHUTDOWN : null);
    }

    public static void main(String[] args) throws Exception {
        com.hypixel.hytale.server.core.Options.parse(new String[0]);
        serverShuttingDown(false);
        EarlyOptions.SHUTDOWN_SAVE_TIMEOUT_SECONDS.setSupplier(() -> 1);
        requireWaits("runtime world removal", StoreShutdownRegression::await);
        serverShuttingDown(true);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                WorldPolicySaveJoin.await(new CompletableFuture<>(), 60, TimeUnit.SECONDS, "Store resource save");
                require(Thread.currentThread().isInterrupted(), "interrupt received during save wait was lost");
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        thread.start();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (thread.isAlive() && thread.getState() != Thread.State.TIMED_WAITING && System.nanoTime() < deadline) Thread.onSpinWait();
        thread.interrupt();
        thread.join(30_000);
        require(!thread.isAlive(), "interrupted save wait did not terminate");
        if (failure.get() != null) throw new AssertionError(failure.get());
        worldConfigSave();
        System.out.println("StoreShutdownRegression PASS");
    }

    private static Object awaitConfigSave(World world, CompletableFuture<?> future) throws Exception {
        Method method = MixinWorldShutdown.class.getDeclaredMethod(
                "refixes$awaitConfigSave", World.class, CompletableFuture.class);
        method.setAccessible(true);
        try {
            return method.invoke(null, world, future);
        } catch (InvocationTargetException failure) {
            if (failure.getCause() instanceof Exception exception) throw exception;
            if (failure.getCause() instanceof Error error) throw error;
            throw new AssertionError(failure.getCause());
        }
    }

    private static void worldConfigSave() throws Exception {
        Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Object unsafe = unsafeField.get(null);
        World world = (World) unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, World.class);
        Path savePath = Files.createTempDirectory("refixes-world-config-save-");
        Field savePathField = World.class.getDeclaredField("savePath");
        savePathField.setAccessible(true);
        savePathField.set(world, savePath);
        serverShuttingDown(false);
        requireWaits("world config save outside shutdown", future -> awaitConfigSave(world, future));
        serverShuttingDown(true);
        requireWaits("world config save without StorageOrdering", future -> awaitConfigSave(world, future));
        System.setProperty("cc.irori.refixes.early.enabledMixins", "MixinWorldShutdown\nMixinWorldTransferCleanup");
        CompletableFuture<Object> write = new CompletableFuture<>();
        long started = System.nanoTime();
        Object result = awaitConfigSave(world, write);
        require(result == null && !write.isDone(), "a timed-out world config save must return without its result");
        require(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(20), "world config save ignored the shutdown limit");
        AtomicBoolean deleted = new AtomicBoolean();
        require(RetiredWorlds.runWhenIdle(savePath, world, () -> deleted.set(true)),
                "a timed-out world config save must keep the world folder owned");
        require(!deleted.get(), "the world folder was released before the world config write ended");
        write.complete("saved");
        require(deleted.get(), "the world folder stayed owned after the world config write ended");
        CompletableFuture<Object> finished = CompletableFuture.completedFuture("saved");
        require("saved".equals(awaitConfigSave(world, finished)), "a finished world config save lost its result");
        require(!RetiredWorlds.runWhenIdle(savePath, world, () -> {}), "a finished world config save kept the folder owned");
        System.clearProperty("cc.irori.refixes.early.enabledMixins");
    }

    private interface Wait {
        Object on(CompletableFuture<?> future) throws Exception;
    }

    private static void requireWaits(String label, Wait wait) throws Exception {
        CompletableFuture<Object> save = new CompletableFuture<>();
        AtomicReference<Object> result = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                result.set(wait.on(save));
            } catch (Throwable error) {
                result.set(error);
            }
        });
        thread.start();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (thread.isAlive() && thread.getState() != Thread.State.WAITING
                && thread.getState() != Thread.State.TIMED_WAITING && System.nanoTime() < deadline) Thread.onSpinWait();
        require(thread.getState() == Thread.State.WAITING, label + " did not wait for the save without a limit");
        save.complete("saved");
        thread.join(30_000);
        require("saved".equals(result.get()), label + " lost the save result: " + result.get());
    }
}
