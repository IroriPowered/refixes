package local.tl;

import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.MovementAudioComponent;
import com.hypixel.hytale.server.core.modules.entity.component.PositionDataComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems.EntityViewer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.joml.Vector3d;

public final class Driver {
    static final String MODE = System.getProperty("tl.mode", "flight");
    static final int RADIUS = Integer.getInteger("tl.viewRadius", 12);
    static final int SPS = Integer.getInteger("tl.sps", 0);
    static final double X0 = Double.parseDouble(System.getProperty("tl.x0", "4000.5"));
    static final double Z0 = Double.parseDouble(System.getProperty("tl.z0", "4000.5"));
    static final double Y0 = Double.parseDouble(System.getProperty("tl.y", "160.5"));
    static final double SPEED = Double.parseDouble(System.getProperty("tl.speed", "13.14"));
    static final long FILL_MAX_MS = Long.getLong("tl.fillMaxMs", 120_000);
    static final long FLIGHT_MS = Long.getLong("tl.flightMs", 60_000);
    static final long TAIL_MS = Long.getLong("tl.tailMs", 20_000);
    static final long SETTLE_MS = Long.getLong("tl.settleMs", 0);
    static final long MAP_WAIT_MS = Long.getLong("tl.mapWaitMs", 0);

    static final List<String> OUT = new ArrayList<>();
    static final List<Map<String, Object>> ROWS = new ArrayList<>();
    static volatile String phase = "boot";
    static World world;
    static PlayerRef player;
    static ChunkTracker tracker;
    static TlHandler handler;
    static volatile boolean pump = true;
    static volatile int pcx, pcy, pcz;
    static volatile double px, py, pz;
    static int[][] SPHERE;
    static final com.sun.management.ThreadMXBean TMX = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    static final com.sun.management.OperatingSystemMXBean OS = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

    public static void start(HytaleServer server) {
        Thread t = new Thread(Driver::run, "tl-driver");
        t.setDaemon(true);
        t.start();
    }

    static void run() {
        String status = "ok";
        String error = null;
        Thread sampler = null;
        try {
            Universe.get().getUniverseReady().get(180, TimeUnit.SECONDS);
            Thread.sleep(2000);
            world = Universe.get().getDefaultWorld();
            Net.startEncoder();
            SPHERE = sphere(RADIUS);
            DISC = disc(RADIUS);
            setPos(X0, Y0, Z0);
            updateSphere(System.nanoTime(), true);
            joinPlayer();
            sampler = new Thread(Driver::sampleLoop, "tl-sampler");
            sampler.setDaemon(true);
            sampler.start();
            switch (MODE) {
                case "flight" -> flight();
                default -> throw new IllegalArgumentException("unknown mode " + MODE);
            }
        } catch (Throwable t) {
            status = "error";
            error = t.toString();
            t.printStackTrace();
        }
        sampling = false;
        try {
            if (sampler != null) sampler.join(3000);
            Map<String, Object> fin = new LinkedHashMap<>();
            fin.put("netByType", adderMap(Net.BY_TYPE));
            fin.put("wireByType", adderMap(Net.WIRE_BY_TYPE));
            fin.put("encodeErrors", Net.ENCODE_ERRORS.get());
            fin.put("maxEncodeQueue", Net.MAX_QUEUE.get());
            fin.put("dupSectionSends", Net.DUP_SECTION_SENDS.sum());
            fin.put("disconnects", handler == null ? -1 : handler.disconnects.get());
            fin.put("lastDisconnect", handler == null ? null : handler.lastDisconnect);
            var wti = Stats.worldThreadId < 0 ? null : TMX.getThreadInfo(Stats.worldThreadId);
            fin.put("worldThreadName", wti == null ? null : wti.getThreadName());
            fin.put("genPaths", Gen.snapshot());
            fin.put("columnRequests", Gen.requests());
            fin.put("refixesPatchCounters", refixesPatchCounters());
            rec("final", fin);
            StringBuilder sb = new StringBuilder("{\"status\":\"" + status + "\"");
            if (error != null) sb.append(",\"error\":").append(json(error));
            sb.append(",\"cases\":[").append(String.join(",", OUT)).append("]");
            synchronized (ROWS) {
                sb.append(",\"rows\":").append(json(ROWS));
            }
            sb.append("}\n");
            Files.writeString(Path.of("tl-result.json"), sb.toString());
        } catch (Exception e) {
            e.printStackTrace();
        }
        pump = false;
        HytaleServer.get().shutdownServer(ShutdownReason.SHUTDOWN);
    }

    static <T> T on(Supplier<T> s) throws Exception {
        return CompletableFuture.supplyAsync(s, world).get(60, TimeUnit.SECONDS);
    }

    static void joinPlayer() throws Exception {
        UUID uuid = UUID.randomUUID();
        handler = new TlHandler(uuid, "tlprobe");
        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
        tracker = new ChunkTracker();
        player = new PlayerRef(holder, uuid, "tlprobe", "en_US", handler, tracker);
        handler.setPlayerRef(player);
        tracker.setDefaultMaxSectionsPerSecond(player);
        if (SPS > 0) tracker.setMaxSectionsPerSecond(SPS);
        holder.putComponent(PlayerRef.getComponentType(), player);
        holder.putComponent(ChunkTracker.getComponentType(), tracker);
        holder.ensureComponent(TransformComponent.getComponentType());
        holder.putComponent(UUIDComponent.getComponentType(), new UUIDComponent(uuid));
        holder.ensureComponent(PositionDataComponent.getComponentType());
        holder.ensureComponent(MovementAudioComponent.getComponentType());
        holder.ensureComponent(Invulnerable.getComponentType());
        Player p = holder.ensureAndGetComponent(Player.getComponentType());
        p.init(uuid, player);
        p.setClientViewRadius(RADIUS);
        holder.addComponent(EntityViewer.getComponentType(), new EntityViewer(RADIUS * 32, handler));
        Thread pumper = new Thread(() -> {
            while (pump) {
                handler.clientReady();
                sleep(20);
            }
        }, "tl-pump");
        pumper.setDaemon(true);
        pumper.start();
        long t0 = System.nanoTime();
        world.addPlayer(player, new Transform(new Vector3d(X0, Y0, Z0)), false, false).get(60, TimeUnit.SECONDS);
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("joinMs", (System.nanoTime() - t0) / 1_000_000);

        tracker = on(() -> {
            Ref<EntityStore> ref = player.getReference();
            return ref.getStore().getComponent(ref, ChunkTracker.getComponentType());
        });
        Player live = on(() -> {
            Ref<EntityStore> ref = player.getReference();
            return ref.getStore().getComponent(ref, Player.getComponentType());
        });
        double[] pos = on(() -> {
            Ref<EntityStore> ref = player.getReference();
            Vector3d v = ref.getStore().getComponent(ref, TransformComponent.getComponentType()).getPosition();
            return new double[] {v.x, v.y, v.z};
        });
        if (SPS > 0) tracker.setMaxSectionsPerSecond(SPS);
        e.put("viewRadius", live.getViewRadius());
        e.put("clientViewRadius", live.getClientViewRadius());
        e.put("maxSectionsPerSecond", tracker.getMaxSectionsPerSecond());
        e.put("maxSectionsPerTick", tracker.getMaxSectionsPerTick());
        e.put("cubicSections", world.getChunkStore().supportsCubicSections());
        e.put("loader", world.getChunkStore().getLoader().getClass().getName());
        e.put("generator", world.getChunkStore().getGenerator().getClass().getName());
        e.put("positionAfterJoin", pos);
        e.put("sphereCells", SPHERE.length);
        e.put("joinPackets", Net.JOINS.get());
        e.put("joinMinSectionY", Net.joinMinSectionY);
        e.put("joinMaxSectionY", Net.joinMaxSectionY);
        rec("join", e);
    }

    static void movePlayer(double x, double y, double z) {
        setPos(x, y, z);
        world.execute(() -> {
            Ref<EntityStore> ref = player.getReference();
            if (ref == null || !ref.isValid()) return;
            TransformComponent tc = ref.getStore().getComponent(ref, TransformComponent.getComponentType());
            tc.teleportPosition(new Vector3d(x, y, z));
        });
    }

    static void setPos(double x, double y, double z) {
        px = x;
        py = y;
        pz = z;
    }

    static Map<String, Object> waitFill(long t0, long maxMs) {
        Map<String, Object> m = new LinkedHashMap<>();
        long tNonDeep = -1, tNonDeep9 = -1, tAll = -1, tTracker = -1, tInBand = -1;
        while (System.nanoTime() - t0 < maxMs * 1_000_000L) {
            long[] b = backlog();
            long ms = (System.nanoTime() - t0) / 1_000_000;
            long missingAll = b[Net.NL];
            long missingNonDeep9 = b[Net.NL + 1];
            long missingNonDeep = missingAll - b[Net.DEEP] - b[Net.OOB_BELOW];
            if (tNonDeep9 < 0 && missingNonDeep9 == 0) tNonDeep9 = ms;
            if (tNonDeep < 0 && missingNonDeep == 0) tNonDeep = ms;
            long missingInBand = missingAll - b[Net.OOB_ABOVE] - b[Net.OOB_BELOW];
            if (tInBand < 0 && missingInBand == 0) tInBand = ms;
            if (tAll < 0 && missingAll == 0) tAll = ms;
            if (tTracker < 0 && trackerCovered()) tTracker = ms;
            if (tInBand >= 0 && tTracker >= 0) break;
            sleep(100);
        }
        m.put("msAllSent", tAll);
        m.put("msInBandSent", tInBand);
        m.put("msNonDeepSent", tNonDeep);
        m.put("msNonDeep9Sent", tNonDeep9);
        m.put("msTrackerCovered", tTracker);
        long[] b = backlog();
        m.put("missingAtEnd", b[Net.NL]);
        m.put("missingInBandAtEnd", b[Net.NL] - b[Net.OOB_ABOVE] - b[Net.OOB_BELOW]);
        return m;
    }

    static void flight() throws Exception {
        phase = "fill";
        long tFill = System.nanoTime();
        Map<String, Object> fill = waitFill(tFill, FILL_MAX_MS);
        fill.put("layers", Net.snapshotLayers());
        fill.put("inBand", inBand());
        rec("fill", fill);
        sleep(1000);
        if (MAP_WAIT_MS > 0) {
            phase = "mapwait";
            Map<String, Object> w = new LinkedHashMap<>();
            int held = Net.MAP.size();
            long changed = System.nanoTime();
            boolean stable = false;
            while (System.nanoTime() - tFill < MAP_WAIT_MS * 1_000_000L) {
                sleep(500);
                long now = System.nanoTime();
                int h = Net.MAP.size();
                if (h != held) {
                    held = h;
                    changed = now;
                }
                if (now - tFill >= 16_000_000_000L && now - changed >= 6_000_000_000L) {
                    stable = true;
                    break;
                }
            }
            w.put("msSinceFillStart", (System.nanoTime() - tFill) / 1_000_000);
            w.put("mapHeld", held);
            w.put("stable", stable);
            rec("mapwait", w);
        }

        Map<String, Object> s0 = snap();
        phase = "flight";
        Net.measuring = true;
        Stats.recordTop = true;
        long t0 = System.nanoTime();
        long tEnd = t0 + FLIGHT_MS * 1_000_000L;
        Map<String, Object> times = new LinkedHashMap<>();
        times.put("flightStartEpochMs", Stats.epochNanos(t0) / 1_000_000);
        while (true) {
            long now = System.nanoTime();
            if (now >= tEnd) break;
            double x = X0 + SPEED * (now - t0) / 1e9;
            movePlayer(x, Y0, Z0);
            updateSphere(now, false);
            sleep(33);
        }
        movePlayer(X0 + SPEED * FLIGHT_MS / 1000.0, Y0, Z0);
        updateSphere(System.nanoTime(), false);
        long t1 = System.nanoTime();
        Stats.recordTop = false;
        times.put("flightEndEpochMs", Stats.epochNanos(t1) / 1_000_000);
        Map<String, Object> s1 = snap();
        phase = "tail";
        Map<String, Object> tail = waitFill(t1, TAIL_MS);
        Map<String, Object> s2 = snap();
        tail.put("inBand", inBand());
        Net.measuring = false;
        times.put("tailEndEpochMs", Stats.epochNanos(System.nanoTime()) / 1_000_000);
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("times", times);
        f.put("flightSeconds", (t1 - t0) / 1e9);
        f.put("distanceBlocks", SPEED * FLIGHT_MS / 1000.0);
        f.put("start", s0);
        f.put("flightEnd", s1);
        f.put("tailEnd", s2);
        f.put("tail", tail);
        if (SETTLE_MS > 0) {
            phase = "settle";
            sleep(SETTLE_MS);
            f.put("settleEnd", snap());
            times.put("settleEndEpochMs", Stats.epochNanos(System.nanoTime()) / 1_000_000);
        }
        f.put("latency", latency());
        List<Map<String, Object>> top = new ArrayList<>();
        for (long[] t : Stats.top()) top.add(Map.of("startEpochMs", t[0] / 1_000_000.0, "wallMs", t[1] / 1e6, "cpuMs", t[2] / 1e6));
        f.put("topTicks", top);
        rec("flight", f);
    }

    static int[][] sphere(int r) {
        List<int[]> l = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++)
            if (dx * dx + dy * dy + dz * dz <= r * r) l.add(new int[] {dx, dy, dz});
        return l.toArray(new int[0][]);
    }

    static synchronized void updateSphere(long now, boolean force) {
        int cx = (int) Math.floor(px) >> 5, cy = (int) Math.floor(py) >> 5, cz = (int) Math.floor(pz) >> 5;
        if (!force && cx == pcx && cy == pcy && cz == pcz) return;
        pcx = cx;
        pcy = cy;
        pcz = cz;
        HashSet<Long> in = new HashSet<>(SPHERE.length * 2);
        for (int[] o : SPHERE) {
            long k = Net.key(cx + o[0], cy + o[1], cz + o[2]);
            in.add(k);
            Net.ENTERED.putIfAbsent(k, now);
        }
        Net.ENTERED.keySet().removeIf(k -> !in.contains(k));
    }

    static Field f(Class<?> c, String n) {
        try {
            Field fl = c.getDeclaredField(n);
            fl.setAccessible(true);
            return fl;
        } catch (Exception e) {
            return null;
        }
    }

    static final Field SENT_RSQ = f(ChunkTracker.class, "sentViewRadiusSq");
    static final Field LOADING = f(ChunkTracker.class, "loadingSections");

    static boolean trackerCovered() {
        try {
            return SENT_RSQ.getInt(tracker) > RADIUS * RADIUS && LOADING.getInt(tracker) == 0;
        } catch (Exception e) {
            return false;
        }
    }

    static long[] backlog() {
        long[] m = new long[Net.NL + 2];
        int cx = pcx, cy = pcy, cz = pcz;
        for (int[] c : DISC) {
            int x = cx + c[0], z = cz + c[1], h = c[2];
            Set<Integer> have = Net.CLIENT.get(Net.col(x, z));
            int[] col = Net.COLS.get(Net.col(x, z));
            int min9 = Integer.MAX_VALUE;
            for (int dx = -1; dx <= 1 && min9 != Integer.MIN_VALUE; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int[] n = Net.COLS.get(Net.col(x + dx, z + dz));
                    if (n == null) {
                        min9 = Integer.MIN_VALUE;
                        break;
                    }
                    min9 = Math.min(min9, n[0] >> 5);
                }
            }
            for (int y = cy - h; y <= cy + h; y++) {
                if (have != null && have.contains(y)) continue;
                int layer;
                if (y >= Net.HEIGHT_SECTIONS) layer = Net.OOB_ABOVE;
                else if (y < 0) layer = Net.OOB_BELOW;
                else if (col == null) layer = Net.UNKNOWN;
                else if (y > col[1] >> 5) layer = Net.ABOVE;
                else if (y >= col[0] >> 5) layer = Net.SURFACE;
                else if (y == (col[0] >> 5) - 1) layer = Net.BELOW1;
                else layer = Net.DEEP;
                m[layer]++;
                m[Net.NL]++;
                boolean d9 = min9 != Integer.MIN_VALUE && y <= min9 - 2;
                if (!d9 && y >= 0) m[Net.NL + 1]++;
            }
        }
        return m;
    }

    static int[][] DISC;

    static int[][] disc(int r) {
        List<int[]> l = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int rem = r * r - dx * dx - dz * dz;
            if (rem < 0) continue;
            l.add(new int[] {dx, dz, (int) Math.floor(Math.sqrt(rem))});
        }
        return l.toArray(new int[0][]);
    }

    static long loaderCounter(String name) {
        try {
            Object loader = world.getChunkStore().getLoader();
            Field fl = f(loader.getClass(), name);
            if (fl == null) return -1;
            return ((java.util.concurrent.atomic.AtomicLong) fl.get(loader)).get();
        } catch (Exception e) {
            return -1;
        }
    }

    static long saverCounter(String name) {
        try {
            Object saver = world.getChunkStore().getSaver();
            Field fl = f(saver.getClass(), name);
            if (fl == null) return -1;
            return ((java.util.concurrent.atomic.AtomicLong) fl.get(saver)).get();
        } catch (Exception e) {
            return -1;
        }
    }

    static Map<String, Object> snap() {
        Map<String, Object> m = new LinkedHashMap<>();
        long now = System.nanoTime();
        m.put("tNanos", now);
        m.put("ticks", Stats.ticks.get());
        m.put("tickWallNanos", Stats.tickWallNanos.get());
        m.put("tickCpuNanos", Stats.tickCpuNanos.get());
        m.put("slowTicks", Stats.slowTicks.get());
        m.put("worldCpuNanos", Stats.worldThreadId < 0 ? -1 : TMX.getThreadCpuTime(Stats.worldThreadId));
        m.put("worldAllocBytes", Stats.worldThreadId < 0 ? -1 : TMX.getThreadAllocatedBytes(Stats.worldThreadId));
        m.put("procCpuNanos", OS.getProcessCpuTime());
        long gcN = 0, gcMs = 0;
        for (GarbageCollectorMXBean g : ManagementFactory.getGarbageCollectorMXBeans()) {
            gcN += g.getCollectionCount();
            gcMs += g.getCollectionTime();
        }
        m.put("gcCount", gcN);
        m.put("gcMs", gcMs);
        m.put("layers", Net.snapshotLayers());
        m.put("columnPackets", Net.COLUMN_PACKETS.sum());
        m.put("columnWire", Net.COLUMN_WIRE.sum());
        m.put("otherWire", Net.OTHER_WIRE.sum());
        m.put("generatedColumns", world.getChunkStore().getTotalGeneratedChunksCount());
        m.put("loaderLoad", loaderCounter("loadCount"));
        m.put("loaderHit", loaderCounter("loadHitCount"));
        m.put("loaderMiss", loaderCounter("loadMissCount"));
        m.put("loaderBytes", loaderCounter("totalBytesLoaded"));
        m.put("saverSave", saverCounter("saveCount"));
        m.put("saverBytes", saverCounter("totalBytesSaved"));
        m.put("threadCpuMs", threadCpu());
        m.put("trackerLoaded", tracker.getLoadedSectionsCount());
        m.put("clientSections", clientCount());
        m.put("mapHeld", Net.MAP.size());
        m.put("mapImages", Net.MAP_IMAGES.sum());
        m.put("mapUnloads", Net.MAP_UNLOADS.sum());
        return m;
    }

    static long clientCount() {
        long n = 0;
        for (Set<Integer> s : Net.CLIENT.values()) n += s.size();
        return n;
    }

    static Map<String, Object> inBand() throws Exception {
        int cx = pcx, cy = pcy, cz = pcz;
        List<String> lines = new ArrayList<>();
        long cells = 0, data = 0, absent = 0, oobHeld = 0;
        for (int[] c : DISC) {
            int x = cx + c[0], z = cz + c[1], h = c[2];
            Set<Integer> have = Net.CLIENT.get(Net.col(x, z));
            for (int y = Math.max(0, cy - h); y <= Math.min(Net.HEIGHT_SECTIONS - 1, cy + h); y++) {
                cells++;
                if (have == null || !have.contains(y)) continue;
                boolean a = Boolean.TRUE.equals(Net.KIND.get(Net.key(x, y, z)));
                if (a) absent++;
                else data++;
                lines.add(x + "," + y + "," + z + "," + (a ? "a" : "d"));
            }
        }
        for (Set<Integer> s : Net.CLIENT.values()) for (int y : s) if (y < 0 || y >= Net.HEIGHT_SECTIONS) oobHeld++;
        java.util.Collections.sort(lines);
        var md = java.security.MessageDigest.getInstance("SHA-256");
        for (String l : lines) md.update((l + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("cells", cells);
        m.put("withData", data);
        m.put("absent", absent);
        m.put("missing", cells - data - absent);
        m.put("outOfBandHeld", oobHeld);
        m.put("sha256", java.util.HexFormat.of().formatHex(md.digest()).substring(0, 16));
        return m;
    }

    static String norm(String name) {
        return name.replaceAll("\\d+", "#");
    }

    static Map<String, Double> threadCpu() {
        Map<String, Double> m = new TreeMap<>();
        long wid = Stats.worldThreadId;
        for (long id : TMX.getAllThreadIds()) {
            long c = TMX.getThreadCpuTime(id);
            if (c <= 0) continue;
            var info = TMX.getThreadInfo(id);
            if (info == null) continue;
            String n = id == wid ? "WORLD" : norm(info.getThreadName());
            m.merge(n, c / 1e6, Double::sum);
        }
        return m;
    }

    static Map<String, Object> latency() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < Net.NL; i++) {
            long n = Net.LAT_N[i].sum();
            if (n == 0) continue;
            Map<String, Object> l = new LinkedHashMap<>();
            l.put("n", n);
            l.put("meanMs", Net.LAT_SUM_MS[i].sum() / (double) n);
            var q = Net.LAT_SAMPLES.get(i);
            if (q != null) {
                int[] a = q.stream().mapToInt(Integer::intValue).toArray();
                Arrays.sort(a);
                if (a.length > 0) {
                    l.put("p50Ms", a[a.length / 2]);
                    l.put("p90Ms", a[(int) (a.length * 0.9)]);
                    l.put("p99Ms", a[Math.min(a.length - 1, (int) (a.length * 0.99))]);
                    l.put("maxMs", a[a.length - 1]);
                }
            }
            m.put(Net.LAYERS[i], l);
        }
        return m;
    }

    static volatile boolean sampling = true;

    static void sampleLoop() {
        Map<String, Object> prev = null;
        long t0 = System.nanoTime();
        while (sampling) {
            sleep(1000);
            Map<String, Object> s;
            try {
                s = snap();
            } catch (Throwable t) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("t", Math.round((System.nanoTime() - t0) / 1e8) / 10.0);
            row.put("phase", phase);
            row.put("x", Math.round(px * 10) / 10.0);
            row.put("epochMs", Stats.epochNanos(System.nanoTime()) / 1_000_000);
            if (prev != null) {
                double dt = ((long) s.get("tNanos") - (long) prev.get("tNanos")) / 1e9;
                row.put("dt", Math.round(dt * 1000) / 1000.0);
                row.put("ticks", d(s, prev, "ticks"));
                row.put("tickWallMs", d(s, prev, "tickWallNanos") / 1e6);
                row.put("tickCpuMs", d(s, prev, "tickCpuNanos") / 1e6);
                row.put("slowTicks", d(s, prev, "slowTicks"));
                row.put("worldCpuMs", d(s, prev, "worldCpuNanos") / 1e6);
                row.put("procCpuMs", d(s, prev, "procCpuNanos") / 1e6);
                row.put("gcCount", d(s, prev, "gcCount"));
                row.put("gcMs", d(s, prev, "gcMs"));
                row.put("genColumns", d(s, prev, "generatedColumns"));
                row.put("loaderLoad", d(s, prev, "loaderLoad"));
                row.put("loaderHit", d(s, prev, "loaderHit"));
                row.put("loaderMiss", d(s, prev, "loaderMiss"));
                row.put("loaderBytes", d(s, prev, "loaderBytes"));
                row.put("saverSave", d(s, prev, "saverSave"));
                row.put("columnPackets", d(s, prev, "columnPackets"));
                row.put("layers", layerDelta(s, prev));
                @SuppressWarnings("unchecked")
                Map<String, Double> a = (Map<String, Double>) s.get("threadCpuMs"), b = (Map<String, Double>) prev.get("threadCpuMs");
                Map<String, Double> th = new TreeMap<>();
                a.forEach((k, v) -> {
                    double dv = v - b.getOrDefault(k, 0.0);
                    if (dv >= 1.0) th.put(k, Math.round(dv * 10) / 10.0);
                });
                row.put("threads", th);
            }
            row.put("maxTickMs", Stats.maxTickWallNanos.getAndSet(0) / 1e6);
            row.put("trackerLoaded", s.get("trackerLoaded"));
            row.put("clientSections", s.get("clientSections"));
            row.put("encodeQueue", Net.queueSize());
            row.put("mapHeld", s.get("mapHeld"));
            try {
                row.put("sentRsq", SENT_RSQ.getInt(tracker));
                row.put("trackerLoading", LOADING.getInt(tracker));
            } catch (Exception ignored) {
            }
            long[] bl = backlog();
            Map<String, Long> blm = new LinkedHashMap<>();
            for (int i = 0; i < Net.NL; i++) if (bl[i] > 0) blm.put(Net.LAYERS[i], bl[i]);
            blm.put("total", bl[Net.NL]);
            blm.put("nonDeep9", bl[Net.NL + 1]);
            row.put("backlog", blm);
            synchronized (ROWS) {
                ROWS.add(row);
            }
            prev = s;
        }
    }

    static long d(Map<String, Object> a, Map<String, Object> b, String k) {
        return ((Number) a.get(k)).longValue() - ((Number) b.get(k)).longValue();
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> layerDelta(Map<String, Object> s, Map<String, Object> p) {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> a = (Map<String, Object>) s.get("layers"), b = (Map<String, Object>) p.get("layers");
        for (String l : Net.LAYERS) {
            Map<String, Object> x = (Map<String, Object>) a.get(l), y = (Map<String, Object>) b.get(l);
            Map<String, Long> m = new LinkedHashMap<>();
            for (String k : x.keySet()) {
                long v = ((Number) x.get(k)).longValue() - ((Number) y.get(k)).longValue();
                if (v != 0) m.put(k, v);
            }
            if (!m.isEmpty()) out.put(l, m);
        }
        return out;
    }

    static Map<String, Long> adderMap(Map<String, java.util.concurrent.atomic.LongAdder> m) {
        Map<String, Long> o = new TreeMap<>();
        m.forEach((k, v) -> o.put(k, v.sum()));
        return o;
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void rec(String name, Map<String, Object> values) {
        OUT.add("{\"case\":" + json(name) + ",\"data\":" + json(values) + "}");
    }

    static String json(Object v) {
        if (v == null) return "null";
        if (v instanceof String s) {
            StringBuilder b = new StringBuilder("\"");
            for (char ch : s.toCharArray()) {
                if (ch == '"' || ch == '\\') b.append('\\').append(ch);
                else if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch));
                else b.append(ch);
            }
            return b.append('"').toString();
        }
        if (v instanceof Number || v instanceof Boolean) {
            if (v instanceof Float f && (f.isNaN() || f.isInfinite())) return json(f.toString());
            if (v instanceof Double dd && (dd.isNaN() || dd.isInfinite())) return json(dd.toString());
            return v.toString();
        }
        if (v instanceof double[] da) {
            List<Object> l = new ArrayList<>();
            for (double x : da) l.add(x);
            return json(l);
        }
        if (v instanceof long[] la) {
            List<Object> l = new ArrayList<>();
            for (long x : la) l.add(x);
            return json(l);
        }
        if (v instanceof Map<?, ?> m) {
            List<String> parts = new ArrayList<>();
            m.forEach((k, val) -> parts.add(json(String.valueOf(k)) + ":" + json(val)));
            return "{" + String.join(",", parts) + "}";
        }
        if (v instanceof Iterable<?> it) {
            List<String> parts = new ArrayList<>();
            it.forEach(x -> parts.add(json(x)));
            return "[" + String.join(",", parts) + "]";
        }
        return json(v.toString());
    }

    private static Object refixesPatchCounters() {
        try {
            Class<?> c = Class.forName("cc.irori.refixes.early.util.PatchCounters", true, Driver.class.getClassLoader());
            if (!c.getField("ENABLED").getBoolean(null)) return "disabled";
            Map<String, Object> out = new LinkedHashMap<>();
            for (Object s : (List<?>) c.getMethod("snapshot").invoke(null)) {
                Class<?> sc = s.getClass();
                out.put((String) sc.getMethod("key").invoke(s), Map.of("on", sc.getMethod("enabled").invoke(s),
                        "reached", sc.getMethod("reached").invoke(s), "effect", sc.getMethod("effect").invoke(s)));
            }
            return out;
        } catch (Throwable t) {
            return "unavailable: " + t;
        }
    }
}
