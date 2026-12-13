package local.hyinit.verify;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.StampedLock;

public final class FluidSerializeRegression {
    private static final int FLUIDS = 40;

    private FluidSerializeRegression() {}

    public static void run() throws Exception {
        FluidSection section = new FluidSection();
        Field lockField = FluidSection.class.getDeclaredField("lock");
        lockField.setAccessible(true);
        StampedLock lock = (StampedLock) lockField.get(section);
        Method setFluidRaw = FluidSection.class.getDeclaredMethod("setFluidRaw", int.class, int.class);
        setFluidRaw.setAccessible(true);

        AtomicReference<Thread> saver = new AtomicReference<>();
        long stamp = lock.writeLock();
        CompletableFuture<Object> save;
        try {
            save = CompletableFuture.supplyAsync(() -> {
                saver.set(Thread.currentThread());
                return FluidSection.CODEC.encode(section, ExtraInfo.THREAD_LOCAL.get());
            });
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            while (!waitsForLock(saver.get())) {
                if (save.isDone()) throw new AssertionError("the save finished while the write lock was held: " + save);
                if (System.nanoTime() > deadline) throw new AssertionError("the save never waited for the fluid lock");
                Thread.sleep(1);
            }
            for (int index = 0; index < 4096; index++) setFluidRaw.invoke(section, index, 2 + index % FLUIDS);
        } finally {
            lock.unlockWrite(stamp);
        }
        try {
            save.get(30, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException failure) {
            throw new AssertionError("a fluid save that raced a palette growth failed: " + failure.getCause(), failure);
        }
        System.out.println("[LocalVerify] Fluid section save under palette growth regression PASS");
    }

    private static boolean waitsForLock(Thread thread) {
        if (thread == null) return false;
        Thread.State state = thread.getState();
        if (state != Thread.State.WAITING && state != Thread.State.TIMED_WAITING) return false;
        for (StackTraceElement frame : thread.getStackTrace()) {
            if (frame.getClassName().equals(StampedLock.class.getName())) return true;
        }
        return false;
    }
}
