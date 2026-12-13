package local.tl;

import com.hypixel.hytale.protocol.CachedPacket;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.io.PacketIO;
import com.hypixel.hytale.protocol.io.PacketStatsRecorder;
import com.hypixel.hytale.protocol.packets.player.JoinWorld;
import com.hypixel.hytale.protocol.packets.worldmap.MapChunk;
import com.hypixel.hytale.protocol.packets.worldmap.UpdateWorldMap;
import com.hypixel.hytale.protocol.packets.world.ClearChunks;
import com.hypixel.hytale.protocol.packets.world.SetAbsentChunks;
import com.hypixel.hytale.protocol.packets.world.SetChunk;
import com.hypixel.hytale.protocol.packets.world.SetChunkEnvironments;
import com.hypixel.hytale.protocol.packets.world.SetColumn;
import com.hypixel.hytale.protocol.packets.world.SetFluids;
import com.hypixel.hytale.protocol.packets.world.UnloadChunk;
import com.hypixel.hytale.protocol.packets.world.UnloadChunks;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.PooledByteBufAllocator;
import java.lang.foreign.MemorySegment;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

public final class Net {
    public static final String[] LAYERS = {"oobAbove", "above", "surface", "below1", "deep", "oobBelow", "unknown"};
    public static final int OOB_ABOVE = 0, ABOVE = 1, SURFACE = 2, BELOW1 = 3, DEEP = 4, OOB_BELOW = 5, UNKNOWN = 6;
    public static final int NL = LAYERS.length;
    public static final int HEIGHT_SECTIONS = 10;

    public static final ConcurrentHashMap<Long, int[]> COLS = new ConcurrentHashMap<>();

    public static final ConcurrentHashMap<Long, Set<Integer>> CLIENT = new ConcurrentHashMap<>();

    public static final ConcurrentHashMap<Long, Long> ENTERED = new ConcurrentHashMap<>();

    public static final LongAdder[] SET_CHUNK = adders(), ABSENT = adders(), RAW = adders(), WIRE = adders(), DEEP9 = adders();
    public static final LongAdder COLUMN_PACKETS = new LongAdder(), COLUMN_RAW = new LongAdder(), COLUMN_WIRE = new LongAdder();
    public static final LongAdder OTHER_PACKETS = new LongAdder(), OTHER_RAW = new LongAdder(), OTHER_WIRE = new LongAdder();
    public static final LongAdder UNLOADED_SECTIONS = new LongAdder(), UNLOADED_COLUMNS = new LongAdder();
    public static final LongAdder DUP_SECTION_SENDS = new LongAdder();

    public static final ConcurrentHashMap<Long, Boolean> KIND = new ConcurrentHashMap<>();

    public static final Set<Long> MAP = ConcurrentHashMap.newKeySet();
    public static final LongAdder MAP_IMAGES = new LongAdder(), MAP_UNLOADS = new LongAdder();

    public static volatile Integer joinMinSectionY, joinMaxSectionY;
    public static final AtomicLong JOINS = new AtomicLong();
    public static final ConcurrentHashMap<String, LongAdder> BY_TYPE = new ConcurrentHashMap<>();
    public static final ConcurrentHashMap<String, LongAdder> WIRE_BY_TYPE = new ConcurrentHashMap<>();
    public static final AtomicLong ENCODE_ERRORS = new AtomicLong();
    public static final AtomicLong MAX_QUEUE = new AtomicLong();

    public static final long[] BUCKETS = {50, 100, 250, 500, 1000, 2000, 4000, 8000, 16000, 32000, 64000, Long.MAX_VALUE};
    public static final AtomicLong[][] LAT = new AtomicLong[NL][BUCKETS.length];
    public static final LongAdder[] LAT_SUM_MS = adders(), LAT_N = adders();

    public static volatile boolean measuring = false;

    public static final ConcurrentHashMap<Integer, java.util.concurrent.ConcurrentLinkedQueue<Integer>> LAT_SAMPLES = new ConcurrentHashMap<>();

    static {
        for (int i = 0; i < NL; i++) for (int j = 0; j < BUCKETS.length; j++) LAT[i][j] = new AtomicLong();
    }

    static LongAdder[] adders() {
        LongAdder[] a = new LongAdder[NL];
        for (int i = 0; i < NL; i++) a[i] = new LongAdder();
        return a;
    }

    public static long key(int x, int y, int z) {
        return ((long) (x & 0x1FFFFF) << 42) | ((long) (y & 0x1FFFFF) << 21) | (z & 0x1FFFFF);
    }

    public static long col(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    public static int layer(int x, int y, int z) {
        if (y >= HEIGHT_SECTIONS) return OOB_ABOVE;
        if (y < 0) return OOB_BELOW;
        int[] c = COLS.get(col(x, z));
        if (c == null) return UNKNOWN;
        int minS = c[0] >> 5, maxS = c[1] >> 5;
        if (y > maxS) return ABOVE;
        if (y >= minS) return SURFACE;
        if (y == minS - 1) return BELOW1;
        return DEEP;
    }

    public static boolean deep9(int x, int y, int z) {
        int min = Integer.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int[] c = COLS.get(col(x + dx, z + dz));
                if (c == null) return false;
                min = Math.min(min, c[0] >> 5);
            }
        }
        return y <= min - 2;
    }

    record Item(Packet packet, Class<? extends Packet> type, int kind, int layer, int count, boolean deep9) {}

    static final int K_SECTION = 0, K_ABSENT = 1, K_COLUMN = 2, K_OTHER = 3;
    static final LinkedBlockingQueue<Item> Q = new LinkedBlockingQueue<>();
    static Field cachedBytesF;
    static volatile Thread encoder;

    static {
        try {
            cachedBytesF = CachedPacket.class.getDeclaredField("cachedBytes");
            cachedBytesF.setAccessible(true);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static synchronized void startEncoder() {
        if (encoder != null) return;
        Thread t = new Thread(Net::encodeLoop, "tl-encode");
        t.setDaemon(true);
        t.start();
        encoder = t;
    }

    static MemorySegment segment(CachedPacket<?> cp) throws IllegalAccessException {
        ByteBuf b = (ByteBuf) cachedBytesF.get(cp);
        return MemorySegment.ofArray(b.array()).asSlice(b.arrayOffset() + b.readerIndex(), b.readableBytes());
    }

    @SuppressWarnings("unchecked")
    public static void out(ToClientPacket p) {
        if (p == null) return;
        long now = System.nanoTime();
        Class<? extends Packet> type = p instanceof CachedPacket<?> cp ? (Class<? extends Packet>) cp.getPacketType() : p.getClass();
        BY_TYPE.computeIfAbsent(type.getSimpleName(), k -> new LongAdder()).increment();
        try {
            if (type == SetChunk.class || type == SetFluids.class || type == SetChunkEnvironments.class) {
                int x, y, z;
                if (p instanceof CachedPacket<?> cp) {
                    MemorySegment m = segment(cp);
                    if (type == SetChunk.class) {
                        x = SetChunk.getX(m, 0); y = SetChunk.getY(m, 0); z = SetChunk.getZ(m, 0);
                    } else if (type == SetFluids.class) {
                        x = SetFluids.getX(m, 0); y = SetFluids.getY(m, 0); z = SetFluids.getZ(m, 0);
                    } else {
                        x = SetChunkEnvironments.getX(m, 0); y = SetChunkEnvironments.getY(m, 0); z = SetChunkEnvironments.getZ(m, 0);
                    }
                } else if (p instanceof SetChunk s) {
                    x = s.x; y = s.y; z = s.z;
                } else if (p instanceof SetFluids s) {
                    x = s.x; y = s.y; z = s.z;
                } else {
                    SetChunkEnvironments s = (SetChunkEnvironments) p;
                    x = s.x; y = s.y; z = s.z;
                }
                int layer = layer(x, y, z);
                boolean d9 = deep9(x, y, z);
                if (type == SetChunk.class) {
                    arrived(x, y, z, layer, d9, now, false);
                    SET_CHUNK[layer].increment();
                    if (d9) DEEP9[layer].increment();
                }
                Q.add(new Item(p, type, K_SECTION, layer, 1, d9));
            } else if (type == SetAbsentChunks.class) {
                SetAbsentChunks a = p instanceof CachedPacket<?> cp ? SetAbsentChunks.toObject(segment(cp)) : (SetAbsentChunks) p;
                int[] ys = a.ys == null ? new int[0] : a.ys;

                for (int y : ys) {
                    int layer = layer(a.x, y, a.z);
                    boolean d9 = deep9(a.x, y, a.z);
                    arrived(a.x, y, a.z, layer, d9, now, true);
                    ABSENT[layer].increment();
                    if (d9) DEEP9[layer].increment();
                }
                if (ys.length > 0) Q.add(new Item(p, type, K_ABSENT, -1, ys.length, false));
                else Q.add(new Item(p, type, K_OTHER, -1, 0, false));
            } else if (type == SetColumn.class) {
                SetColumn c = p instanceof CachedPacket<?> cp ? SetColumn.toObject(segment(cp)) : (SetColumn) p;
                int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, known = 0;
                if (c.heightmap != null) {
                    for (int h : c.heightmap) {
                        if (h == Integer.MIN_VALUE) continue;
                        known++;
                        min = Math.min(min, h);
                        max = Math.max(max, h);
                    }
                }
                if (known > 0) COLS.put(col(c.x, c.z), new int[] {min, max, known});
                COLUMN_PACKETS.increment();
                Q.add(new Item(p, type, K_COLUMN, -1, 0, false));
            } else if (type == UnloadChunks.class) {
                UnloadChunks u = p instanceof CachedPacket<?> cp ? UnloadChunks.toObject(segment(cp)) : (UnloadChunks) p;
                if (u.sections != null) {
                    for (int i = 0; i + 2 < u.sections.length; i += 3) {
                        Set<Integer> s = CLIENT.get(col(u.sections[i], u.sections[i + 2]));
                        if (s != null && s.remove(u.sections[i + 1])) UNLOADED_SECTIONS.increment();
                    }
                }
                if (u.columns != null) {
                    for (int i = 0; i + 1 < u.columns.length; i += 2) {
                        Set<Integer> s = CLIENT.remove(col(u.columns[i], u.columns[i + 1]));
                        UNLOADED_COLUMNS.increment();
                        if (s != null) UNLOADED_SECTIONS.add(s.size());
                    }
                }
                Q.add(new Item(p, type, K_OTHER, -1, 0, false));
            } else if (type == UnloadChunk.class) {
                UnloadChunk u = p instanceof CachedPacket<?> cp ? UnloadChunk.toObject(segment(cp)) : (UnloadChunk) p;
                Set<Integer> s = CLIENT.remove(col(u.chunkX, u.chunkZ));
                UNLOADED_COLUMNS.increment();
                if (s != null) UNLOADED_SECTIONS.add(s.size());
                Q.add(new Item(p, type, K_OTHER, -1, 0, false));
            } else if (type == UpdateWorldMap.class) {
                UpdateWorldMap u = p instanceof CachedPacket<?> cp ? UpdateWorldMap.toObject(segment(cp)) : (UpdateWorldMap) p;
                if (u.chunks != null) {
                    for (MapChunk c : u.chunks) {
                        if (c.image != null) {
                            MAP.add(col(c.chunkX, c.chunkZ));
                            MAP_IMAGES.increment();
                        } else if (MAP.remove(col(c.chunkX, c.chunkZ))) {
                            MAP_UNLOADS.increment();
                        }
                    }
                }
                Q.add(new Item(p, type, K_OTHER, -1, 0, false));
            } else if (type == JoinWorld.class) {
                JoinWorld j = p instanceof CachedPacket<?> cp ? JoinWorld.toObject(segment(cp)) : (JoinWorld) p;
                joinMinSectionY = null;
                joinMaxSectionY = null;
                JOINS.incrementAndGet();
                Q.add(new Item(p, type, K_OTHER, -1, 0, false));
            } else if (type == ClearChunks.class) {
                CLIENT.clear();
                Q.add(new Item(p, type, K_OTHER, -1, 0, false));
            } else {
                Q.add(new Item(p, type, K_OTHER, -1, 0, false));
            }
        } catch (Throwable t) {
            ENCODE_ERRORS.incrementAndGet();
            if (ENCODE_ERRORS.get() < 5) t.printStackTrace();
        }
        long qs = Q.size();
        if (qs > MAX_QUEUE.get()) MAX_QUEUE.set(qs);
    }

    static void arrived(int x, int y, int z, int layer, boolean d9, long now, boolean absent) {
        Set<Integer> s = CLIENT.computeIfAbsent(col(x, z), k -> ConcurrentHashMap.newKeySet());
        if (!s.add(y)) DUP_SECTION_SENDS.increment();
        KIND.put(key(x, y, z), absent);
        Long t0 = ENTERED.get(key(x, y, z));
        if (t0 != null && measuring) {
            long ms = (now - t0) / 1_000_000L;
            int b = 0;
            while (ms > BUCKETS[b]) b++;
            LAT[layer][b].incrementAndGet();
            LAT_SUM_MS[layer].add(ms);
            LAT_N[layer].increment();
            var q = LAT_SAMPLES.computeIfAbsent(layer, k -> new java.util.concurrent.ConcurrentLinkedQueue<>());
            if (LAT_N[layer].sum() < 200_000) q.add((int) Math.min(ms, Integer.MAX_VALUE));
        }
    }

    public static boolean has(int x, int y, int z) {
        Set<Integer> s = CLIENT.get(col(x, z));
        return s != null && s.contains(y);
    }

    static void encodeLoop() {
        ByteBuf out = PooledByteBufAllocator.DEFAULT.heapBuffer(1 << 20);
        int[] sizes = new int[2];
        PacketStatsRecorder rec = new PacketStatsRecorder() {
            @Override
            public void recordSend(int id, int uncompressed, int compressed) {
                sizes[0] = uncompressed;
                sizes[1] = compressed;
            }

            @Override
            public void recordReceive(int id, int a, int b) {}

            @Override
            public PacketStatsRecorder.PacketStatsEntry getEntry(int id) {
                return null;
            }
        };
        while (true) {
            Item it;
            try {
                it = Q.take();
            } catch (InterruptedException e) {
                return;
            }
            try {
                out.clear();
                sizes[0] = sizes[1] = 0;
                PacketIO.writeFramedPacket(it.packet(), it.type(), out, PooledByteBufAllocator.DEFAULT, rec);
                long wire = out.readableBytes();
                long raw = sizes[0] + 8L;
                WIRE_BY_TYPE.computeIfAbsent(it.type().getSimpleName(), k -> new LongAdder()).add(wire);
                switch (it.kind()) {
                    case K_SECTION -> {
                        RAW[it.layer()].add(raw);
                        WIRE[it.layer()].add(wire);
                    }
                    case K_ABSENT -> {
                        SetAbsentChunks a = it.packet() instanceof CachedPacket<?> cp ? SetAbsentChunks.toObject(segment(cp)) : (SetAbsentChunks) it.packet();
                        int n = a.ys.length;
                        for (int y : a.ys) {
                            int layer = layer(a.x, y, a.z);
                            RAW[layer].add(raw / n);
                            WIRE[layer].add(wire / n);
                        }
                    }
                    case K_COLUMN -> {
                        COLUMN_RAW.add(raw);
                        COLUMN_WIRE.add(wire);
                    }
                    default -> {
                        OTHER_PACKETS.increment();
                        OTHER_RAW.add(raw);
                        OTHER_WIRE.add(wire);
                    }
                }
            } catch (Throwable t) {
                ENCODE_ERRORS.incrementAndGet();
                if (ENCODE_ERRORS.get() < 5) t.printStackTrace();
            }
        }
    }

    public static int queueSize() {
        return Q.size();
    }

    public static Map<String, Object> snapshotLayers() {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < NL; i++) {
            Map<String, Object> l = new java.util.LinkedHashMap<>();
            l.put("setChunk", SET_CHUNK[i].sum());
            l.put("absent", ABSENT[i].sum());
            l.put("rawBytes", RAW[i].sum());
            l.put("wireBytes", WIRE[i].sum());
            l.put("deep9", DEEP9[i].sum());
            m.put(LAYERS[i], l);
        }
        return m;
    }
}
