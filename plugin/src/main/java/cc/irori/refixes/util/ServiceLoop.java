package cc.irori.refixes.util;

import cc.irori.refixes.Refixes;
import cc.irori.refixes.early.util.RefixesScheduler;
import com.hypixel.hytale.logger.HytaleLogger;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class ServiceLoop implements Runnable {
    private static final HytaleLogger LOGGER = Logs.logger();
    private static final long REPEAT_LOG_NANOS = TimeUnit.MINUTES.toNanos(10);

    private final String feature;
    private final Runnable step;
    private final Runnable onStop;
    private volatile ScheduledFuture<?> future;
    private volatile boolean stopped;
    private long failures;
    private long unreported;
    private long lastReport;

    private ServiceLoop(String feature, Runnable step, Runnable onStop) {
        this.feature = feature;
        this.step = step;
        this.onStop = onStop;
    }

    public static ServiceLoop schedule(
            String feature, Runnable step, Runnable onStop, long initialDelayMs, long periodMs) {
        ServiceLoop loop = new ServiceLoop(feature, step, onStop);
        loop.future = RefixesScheduler.get().scheduleAtFixedRate(loop, initialDelayMs, periodMs, TimeUnit.MILLISECONDS);
        return loop;
    }

    public static Runnable guard(ServiceLoop loop, Runnable work) {
        return loop == null ? work : loop.guard(work);
    }

    public Runnable guard(Runnable work) {
        return new GuardedTask(work);
    }

    private final class GuardedTask implements Runnable {
        private final Runnable work;
        private final long queuedAt = System.nanoTime();
        private long startedAt;
        private long finishedAt;

        private GuardedTask(Runnable work) {
            this.work = work;
        }

        @Override
        public void run() {
            startedAt = System.nanoTime();
            try {
                runGuarded(work);
            } finally {
                finishedAt = System.nanoTime();
            }
        }

        @Override
        public String toString() {
            return "Refixes " + feature + " (queue " + TimeUnit.NANOSECONDS.toMicros(startedAt - queuedAt)
                    + " us, execution " + TimeUnit.NANOSECONDS.toMicros(finishedAt - startedAt) + " us)";
        }
    }

    private void runGuarded(Runnable work) {
        if (stopped) return;
        try {
            work.run();
        } catch (VirtualMachineError fatal) {
            throw fatal;
        } catch (LinkageError error) {
            if (!stop(error)) return;
            try {
                RefixesScheduler.get().execute(this::cleanUp);
            } catch (RuntimeException rejected) {
                cleanUp();
            }
        } catch (Throwable failure) {
            failed(failure);
        }
    }

    public void cancel() {
        ScheduledFuture<?> scheduled = future;
        if (scheduled != null) scheduled.cancel(false);
    }

    @Override
    public void run() {
        if (stopped) return;
        try {
            step.run();
        } catch (VirtualMachineError fatal) {
            throw fatal;
        } catch (LinkageError error) {
            if (stop(error)) cleanUp();
        } catch (Throwable failure) {
            failed(failure);
        }
    }

    private synchronized void failed(Throwable failure) {
        long now = System.nanoTime();
        failures++;
        if (failures == 1) {
            lastReport = now;
            LOGGER.atSevere().withCause(failure).log(
                    "%s failed and keeps running. Repeated failures are logged at most every 10 minutes", feature);
        } else if (now - lastReport >= REPEAT_LOG_NANOS) {
            LOGGER.atSevere().withCause(failure).log(
                    "%s failed %d more times since the last report, %d in total", feature, unreported + 1, failures);
            lastReport = now;
            unreported = 0;
        } else {
            unreported++;
        }
    }

    private boolean stop(LinkageError error) {
        synchronized (this) {
            if (stopped) return false;
            stopped = true;
        }
        cancel();
        LOGGER.atSevere().withCause(error).log(
                "%s stopped and stays off until the server restarts. This Hytale version lacks code it needs."
                        + " Update Refixes for this Hytale version or turn the feature off",
                feature);
        return true;
    }

    private void cleanUp() {
        if (onStop != null) {
            try {
                onStop.run();
            } catch (Throwable cleanup) {
                LOGGER.atSevere().withCause(cleanup).log("%s could not undo its changes after it stopped", feature);
            }
        }
        Refixes.featureStopped(feature);
    }
}
