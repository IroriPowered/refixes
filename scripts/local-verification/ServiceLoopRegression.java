package cc.irori.refixes.util;

import static local.hyinit.verify.RegressionRunner.require;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class ServiceLoopRegression {
    public static void main(String[] args) throws Exception {
        queuedWorkStopsFeature();
        queuedFailureKeepsFeature();
        System.out.println("ServiceLoopRegression passed");
    }

    private static void queuedWorkStopsFeature() throws Exception {
        ConcurrentLinkedQueue<Runnable> worldQueue = new ConcurrentLinkedQueue<>();
        AtomicInteger steps = new AtomicInteger();
        AtomicInteger stops = new AtomicInteger();
        CountDownLatch stopped = new CountDownLatch(1);
        AtomicReference<ServiceLoop> loop = new AtomicReference<>();
        CountDownLatch queued = new CountDownLatch(2);
        loop.set(ServiceLoop.schedule(
                "Queued linkage regression",
                () -> {
                    steps.incrementAndGet();
                    worldQueue.add(ServiceLoop.guard(loop.get(), () -> {
                        throw new NoSuchMethodError("World.missing()");
                    }));
                    queued.countDown();
                },
                () -> {
                    stops.incrementAndGet();
                    stopped.countDown();
                },
                0,
                20));
        require(queued.await(5, TimeUnit.SECONDS), "the loop never queued world work");
        Throwable escaped = null;
        Runnable work;
        while ((work = worldQueue.poll()) != null) {
            try {
                work.run();
            } catch (Throwable error) {
                escaped = error;
            }
        }
        require(escaped == null, "a missing Hytale method in queued world work reached the world thread: " + escaped);
        require(stopped.await(5, TimeUnit.SECONDS), "a missing Hytale method in queued world work did not stop the feature");
        int settled = steps.get();
        Thread.sleep(200);
        require(steps.get() == settled, "the loop kept running after its queued work stopped the feature");
        require(stops.get() == 1, "the feature undid its changes " + stops.get() + " times");
        AtomicInteger late = new AtomicInteger();
        ServiceLoop.guard(loop.get(), late::incrementAndGet).run();
        require(late.get() == 0, "work queued before the feature stopped still ran on the world thread");
    }

    private static void queuedFailureKeepsFeature() throws Exception {
        AtomicInteger stops = new AtomicInteger();
        CountDownLatch ran = new CountDownLatch(3);
        AtomicReference<ServiceLoop> loop = new AtomicReference<>();
        loop.set(ServiceLoop.schedule(
                "Queued failure regression",
                () -> {
                    ran.countDown();
                    ServiceLoop.guard(loop.get(), () -> {
                        throw new IllegalStateException("expected");
                    }).run();
                },
                stops::incrementAndGet,
                0,
                20));
        require(ran.await(5, TimeUnit.SECONDS), "an ordinary failure in queued world work stopped the loop");
        loop.get().cancel();
        require(stops.get() == 0, "an ordinary failure in queued world work stopped the feature");
    }
}
