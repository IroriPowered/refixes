package cc.irori.refixes.early.util;

public final class AdaptivePacing {
    public record Bounds(int minimum, int start, int maximum, int perTick, int busyMs) {
        public Bounds {
            if (!valid(minimum, start, maximum, perTick, busyMs)) {
                throw new IllegalArgumentException("Invalid adaptive chunk streaming bounds");
            }
        }

        public static boolean valid(int minimum, int start, int maximum, int perTick, int busyMs) {
            return minimum > 0
                    && minimum <= start
                    && start <= maximum
                    && perTick > 0
                    && perTick <= Integer.MAX_VALUE / 9
                    && busyMs > 0;
        }

        int grow(int rate) {
            return rate + Math.min(maximum - rate, Math.max(1, rate / 2));
        }

        int cut(int rate) {
            return Math.max(minimum, rate / 2);
        }
    }

    public static final class WorldLimit {
        private final Bounds bounds;
        private int limit;
        private int quiet;

        public WorldLimit(Bounds bounds) {
            this.bounds = bounds;
            limit = bounds.maximum;
        }

        public int limit() {
            return limit;
        }

        public int update(long previousBusyNs) {
            if (previousBusyNs >= bounds.busyMs * 1_000_000L) {
                limit = Math.min(bounds.start, bounds.cut(limit));
                quiet = 0;
            } else if (limit < bounds.maximum && ++quiet == 6) {
                limit = bounds.grow(limit);
                quiet = 0;
            }
            return limit;
        }
    }

    private static final long SECOND = 1_000_000_000L;
    private final Bounds bounds;
    private int network;
    private int clearTicks;
    private boolean blocked;
    private long progressAt;
    private int sections;
    private long bytes;
    private int costSections;
    private long costBytes;
    private double bytesPerSection;
    private boolean haveRecovery;
    private long recoveryAt;
    private long recoveryBytes;
    private long bandwidth;

    public AdaptivePacing(Bounds bounds) {
        this.bounds = bounds;
        network = bounds.start;
    }

    public int networkLimit() {
        return network;
    }

    public long estimatedBytesPerSecond() {
        return bandwidth;
    }

    public void reset(long now, int count, long total) {
        network = bounds.start;
        clearTicks = 0;
        blocked = false;
        progressAt = now;
        costSections = sections = count;
        costBytes = bytes = total;
        bytesPerSection = 0;
        haveRecovery = false;
        bandwidth = 0;
    }

    private int target() {
        return Math.clamp(Math.round(1.25 * bandwidth / bytesPerSection), bounds.minimum, bounds.maximum);
    }

    private void recover(long now) {
        long elapsed = now - recoveryAt;
        if (haveRecovery
                && elapsed >= SECOND / 10
                && elapsed <= 3 * SECOND
                && bytes > recoveryBytes
                && bytesPerSection > 0) {
            long sample = Math.round((bytes - recoveryBytes) * (double) SECOND / elapsed);
            bandwidth = bandwidth == 0 ? sample : Math.round(0.5 * (bandwidth + (double) sample));
            network = target();
        } else if (!haveRecovery) {
            network = Math.max(network, Math.min(bounds.start, bounds.grow(network)));
        }
        haveRecovery = true;
        recoveryAt = now;
        recoveryBytes = bytes;
    }

    public int update(long now, int count, long total, boolean writable, int worldLimit, boolean clientBusy) {
        if (count < sections || total < bytes || (!blocked && now - progressAt >= SECOND)) {
            reset(now, count, total);
        }
        boolean progress = count != sections;
        if (progress) {
            sections = count;
            progressAt = now;
        }
        bytes = total;
        if (sections - costSections >= 64 && bytes > costBytes) {
            double cost = (bytes - costBytes) / (double) (sections - costSections);
            bytesPerSection = bytesPerSection == 0 ? cost : 0.75 * bytesPerSection + 0.25 * cost;
            costSections = sections;
            costBytes = bytes;
        }
        if (!writable) {
            if (!blocked) {
                int reduced = bounds.cut(network);
                if (bandwidth > 0) reduced = Math.max(reduced, Math.min(network, target()));
                network = reduced;
                blocked = true;
            }
            clearTicks = 0;
        } else if (blocked) {
            blocked = false;
            progressAt = now;
            recover(now);
        } else if (clientBusy || network >= worldLimit) {
            clearTicks = 0;
        } else if (progress && ++clearTicks >= 6) {
            network = bounds.grow(network);
            clearTicks = 0;
        }
        return Math.min(clientBusy ? Math.min(bounds.start, worldLimit) : worldLimit, network);
    }
}
