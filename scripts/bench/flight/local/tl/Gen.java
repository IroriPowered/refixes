package local.tl;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.Collectors;

public final class Gen {
    static final ConcurrentHashMap<String, LongAdder> PATHS = new ConcurrentHashMap<>();
    static final StackWalker SW = StackWalker.getInstance();

    public static void record() {
        String path = SW.walk(s -> s.skip(2)
                .filter(f -> !f.getClassName().startsWith("java.") && !f.getClassName().contains("ChunkGrid") && !f.getClassName().startsWith("local.tl"))
                .limit(4)
                .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName())
                .collect(Collectors.joining(" < ")));
        PATHS.computeIfAbsent(Thread.currentThread().getName().replaceAll("\\d+", "#") + " | " + path, k -> new LongAdder()).increment();
    }

    static final ConcurrentHashMap<String, LongAdder> REQ = new ConcurrentHashMap<>();

    public static void request(int flags) {
        String path = SW.walk(s -> s.skip(2)
                .filter(f -> !f.getClassName().startsWith("java.") && !f.getClassName().contains("ChunkGrid") && !f.getClassName().contains("ChunkStore")
                        && !f.getClassName().startsWith("local.tl"))
                .limit(5)
                .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName())
                .collect(Collectors.joining(" < ")));
        REQ.computeIfAbsent("flags=" + flags + " | " + Thread.currentThread().getName().replaceAll("\\d+", "#") + " | " + path, k -> new LongAdder()).increment();
    }

    public static Map<String, Long> requests() {
        Map<String, Long> m = new TreeMap<>();
        REQ.forEach((k, v) -> m.put(k, v.sum()));
        return m;
    }

    public static Map<String, Long> snapshot() {
        Map<String, Long> m = new TreeMap<>();
        PATHS.forEach((k, v) -> m.put(k, v.sum()));
        return m;
    }
}
