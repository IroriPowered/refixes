package cc.irori.refixes.early.util;

public final class RandomTickScope {

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private RandomTickScope() {}

    public static int[] enter() {
        int[] depth = DEPTH.get();
        depth[0]++;
        return depth;
    }

    public static void exit(int[] depth) {
        depth[0]--;
    }

    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }
}
