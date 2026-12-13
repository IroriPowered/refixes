package local.tl;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public final class Stats {
    static final com.sun.management.ThreadMXBean TMX = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    public static final long EPOCH_BASE_NANOS = System.currentTimeMillis() * 1_000_000L;
    public static final long NANO_BASE = System.nanoTime();

    public static final AtomicLong ticks = new AtomicLong();
    public static final AtomicLong tickWallNanos = new AtomicLong();
    public static final AtomicLong tickCpuNanos = new AtomicLong();
    public static final AtomicLong maxTickWallNanos = new AtomicLong();
    public static final AtomicLong slowTicks = new AtomicLong();
    public static volatile long worldThreadId = -1;
    static long tickStart, tickCpuStart;

    static final List<long[]> TOP = new ArrayList<>();
    public static volatile boolean recordTop = false;
    static final int TOP_N = 25;

    public static long epochNanos(long nano) {
        return EPOCH_BASE_NANOS + (nano - NANO_BASE);
    }

    public static void head() {
        if (worldThreadId < 0) worldThreadId = Thread.currentThread().threadId();
        tickStart = System.nanoTime();
        tickCpuStart = TMX.getCurrentThreadCpuTime();
    }

    public static void ret() {
        if (tickStart == 0) return;
        long wall = System.nanoTime() - tickStart;
        long cpu = TMX.getCurrentThreadCpuTime() - tickCpuStart;
        ticks.incrementAndGet();
        tickWallNanos.addAndGet(wall);
        tickCpuNanos.addAndGet(cpu);
        if (wall > maxTickWallNanos.get()) maxTickWallNanos.set(wall);
        if (wall > 33_333_333L) slowTicks.incrementAndGet();
        if (recordTop) {
            synchronized (TOP) {
                if (TOP.size() < TOP_N || wall > TOP.get(TOP.size() - 1)[1]) {
                    TOP.add(new long[] {epochNanos(tickStart), wall, cpu});
                    TOP.sort((a, b) -> Long.compare(b[1], a[1]));
                    if (TOP.size() > TOP_N) TOP.remove(TOP.size() - 1);
                }
            }
        }
    }

    public static List<long[]> top() {
        synchronized (TOP) {
            return new ArrayList<>(TOP);
        }
    }
}
