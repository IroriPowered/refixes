package local.ai;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.console.ConsoleSender;
import com.hypixel.hytale.server.core.entity.Frozen;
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
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.components.StepComponent;
import com.hypixel.hytale.server.npc.role.support.MarkedEntitySupport;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.joml.Vector3d;

public final class Driver {
    static final List<String> OUT = new ArrayList<>();
    static World w;
    static Store<EntityStore> st;
    static PlayerRef player;
    static TpHandler handler;
    static volatile boolean pump = true;
    static double px, pz, py;
    static String scenario;
    static final double GROUND = 41.0;
    static final Map<String, Integer> SPAWNS = new TreeMap<>();

    public static void start(HytaleServer server) {
        Thread t = new Thread(() -> run(server), "ai-driver");
        t.setDaemon(true);
        t.start();
    }
    static void run(HytaleServer server) {
        String status = "ok";
        String error = null;
        try {
            Universe.get().getUniverseReady().get(180, TimeUnit.SECONDS);
            Thread.sleep(3000);
            scenario = Files.readString(Path.of("ai-scenario.txt")).trim();
            w = Universe.get().getDefaultWorld();
            st = w.getEntityStore().getStore();
            joinPlayer();
            loadStrip();
            Thread.sleep(2000);
            if (scenario.equals("horde")) horde();
            if (scenario.equals("spawnchange")) spawnChange();
            rec("spawns", new LinkedHashMap<>(SPAWNS));
        } catch (Throwable t) {
            status = "error";
            error = t.toString();
            t.printStackTrace();
        }
        try {
            StringBuilder sb = new StringBuilder("{\"status\":\"" + status + "\",\"scenario\":\"" + scenario + "\"");
            if (error != null) sb.append(",\"error\":").append(json(error));
            sb.append(",\"cases\":[").append(String.join(",", OUT)).append("]}\n");
            Files.writeString(Path.of("ai-result.json"), sb.toString());
        } catch (Exception ignored) {
        }
        pump = false;
        HytaleServer.get().shutdownServer(ShutdownReason.SHUTDOWN);
    }
    static <T> T on(Supplier<T> s) throws Exception {
        return CompletableFuture.supplyAsync(s, w).get(30, TimeUnit.SECONDS);
    }

    static void joinPlayer() throws Exception {
        UUID uuid = UUID.randomUUID();
        handler = new TpHandler(uuid, "aiprobe");
        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
        ChunkTracker tracker = new ChunkTracker();
        player = new PlayerRef(holder, uuid, "aiprobe", "en_US", handler, tracker);
        handler.setPlayerRef(player);
        tracker.setDefaultMaxSectionsPerSecond(player);
        holder.putComponent(PlayerRef.getComponentType(), player);
        holder.putComponent(ChunkTracker.getComponentType(), tracker);
        holder.putComponent(UUIDComponent.getComponentType(), new UUIDComponent(uuid));
        holder.ensureComponent(PositionDataComponent.getComponentType());
        holder.ensureComponent(MovementAudioComponent.getComponentType());
        holder.ensureComponent(Invulnerable.getComponentType());
        Player p = holder.ensureAndGetComponent(Player.getComponentType());
        p.init(uuid, player);
        p.setClientViewRadius(10);
        holder.addComponent(EntityViewer.getComponentType(), new EntityViewer(p.getViewRadius() * 32, handler));
        Thread pumper = new Thread(() -> {
            while (pump) {
                handler.clientReady();
                sleep(20);
            }
        }, "ai-pump");
        pumper.setDaemon(true);
        pumper.start();
        w.addPlayer(player, null, false, false).get(60, TimeUnit.SECONDS);
        sleep(1500);
        on(() -> {
            TransformComponent tc = st.getComponent(player.getReference(), TransformComponent.getComponentType());
            px = Math.floor(tc.getPosition().x()) + 0.5;
            pz = Math.floor(tc.getPosition().z()) + 0.5;
            py = tc.getPosition().y();
            return null;
        });
        rec("player", Map.of("x", px, "y", py, "z", pz));
    }

    static void loadStrip() throws Exception {
        int cx = ChunkUtil.chunkCoordinate(px), cz = ChunkUtil.chunkCoordinate(pz);
        List<CompletableFuture<?>> fs = new ArrayList<>();
        int pad = Integer.getInteger("ai.loadPad", 0);
        for (int dx = -2 - pad; dx <= 9 + pad; dx++) {
            for (int dz = -3 - pad; dz <= 3 + pad; dz++) {
                long idx = ChunkUtil.indexChunk(cx + dx, cz + dz);
                fs.add(w.getChunkStore().getChunkReferenceAsync(idx, GetChunkFlags.SET_TICKING));
            }
        }
        CompletableFuture.allOf(fs.toArray(new CompletableFuture[0])).get(120, TimeUnit.SECONDS);
    }

    static double blockXAtChunkDist(int d) {
        int cx = ChunkUtil.chunkCoordinate(px);
        return (cx + d) * 32 + 16;
    }

    static Map<String, Object> hordeState(List<Ref<EntityStore>> refs) {
        int valid = 0, frozen = 0, marked = 0, minDistance = Integer.MAX_VALUE, maxDistance = 0;
        for (var ref : refs) {
            if (!ref.isValid()) continue;
            valid++;
            var archetype = st.getArchetype(ref);
            if (archetype.contains(Frozen.getComponentType())) frozen++;
            var tc = st.getComponent(ref, TransformComponent.getComponentType());
            int distance = Math.max(Math.abs(ChunkUtil.chunkCoordinate(tc.getPosition().x()) - ChunkUtil.chunkCoordinate(px)),
                    Math.abs(ChunkUtil.chunkCoordinate(tc.getPosition().z()) - ChunkUtil.chunkCoordinate(pz)));
            minDistance = Math.min(minDistance, distance);
            maxDistance = Math.max(maxDistance, distance);
        }
        return Map.of("valid", valid, "frozen", frozen, "throttleMarkers", marked,
                "minChunkDistance", minDistance, "maxChunkDistance", maxDistance);
    }

    static void prepareHordeSections() throws Exception {
        int cx = ChunkUtil.chunkCoordinate(px), cz = ChunkUtil.chunkCoordinate(pz);
        int sy = ChunkUtil.chunkCoordinate(GROUND);
        List<CompletableFuture<?>> futures = new ArrayList<>();
        for (int dx = 6; dx <= 12; dx++)
            for (int dz = -4; dz <= 4; dz++)
                for (int y = sy - 1; y <= sy + 1; y++)
                    futures.add(w.getChunkStore().getChunkSectionReferenceAsync(
                            cx + dx, y, cz + dz, GetChunkFlags.SET_TICKING));
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).get(120, TimeUnit.SECONDS);
    }

    static long pct(long[] sorted, double p) {
        return sorted[Math.max(0, (int) Math.ceil(p * sorted.length) - 1)];
    }

    static Map<String, Object> pcts(long[] xs, double unit) {
        long[] s = xs.clone();
        java.util.Arrays.sort(s);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("n", s.length);
        if (s.length == 0) return m;
        m.put("mean", java.util.Arrays.stream(s).average().orElse(0) / unit);
        m.put("p50", pct(s, 0.50) / unit);
        m.put("p95", pct(s, 0.95) / unit);
        m.put("p99", pct(s, 0.99) / unit);
        m.put("max", s[s.length - 1] / unit);
        return m;
    }

    static Map<String, Object> tickTiming() throws Exception {
        int n = Stats.ttN;
        int tps = on(() -> w.getTps());
        long step = 1_000_000_000L / tps;
        long[] dur = new long[n];
        long[] late = new long[Math.max(0, n - 1)];
        long[] wake = new long[Math.max(0, n - 1)];
        int overrun = 0;
        for (int i = 0; i < n; i++) {
            dur[i] = Stats.ttEnd[i] - Stats.ttStart[i];
            if (dur[i] > step) overrun++;
            if (i > 0) {
                long sched = Stats.ttStart[i - 1] + step;
                late[i - 1] = Stats.ttStart[i] - sched;
                wake[i - 1] = Stats.ttStart[i] - Math.max(sched, Stats.ttEnd[i - 1]);
            }
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stepNanos", step);
        m.put("ticks", n);
        m.put("capped", n >= Stats.TT_CAP);
        m.put("ticksOverStep", overrun);
        m.put("tickMs", pcts(dur, 1e6));
        m.put("startLateUs", pcts(late, 1e3));
        m.put("wakeLateUs", pcts(wake, 1e3));
        return m;
    }

    static void horde() throws Exception {
        prepareHordeSections();
        int count = Integer.getInteger("ai.hordeCount", 100);
        int distance = Integer.getInteger("ai.hordeDistance", 7);
        int duration = Integer.getInteger("ai.hordeMeasureMs", 20000);
        String role = System.getProperty("ai.hordeRole", "Trork_Warrior");
        List<Ref<EntityStore>> refs = new ArrayList<>();
        int side = (int) Math.ceil(Math.sqrt(count));
        on(() -> {
            for (int i = 0; i < count; i++) {
                double x = blockXAtChunkDist(distance) + Integer.getInteger("ai.hordeXOffset", 0) + ((i % side) - (side - 1) / 2.0) * 1.5;
                double z = pz + Integer.getInteger("ai.hordeZOffset", 0) + ((i / side) - (side - 1) / 2.0) * 1.5;
                var result = NPCPlugin.get().spawnNPCWithColumnProbe(st, role, null, w,
                        (int) Math.floor(x), (int) Math.floor(z), GROUND, Rotation3f.ZERO,
                        (npc, ref, store) -> refs.add(ref));
                SPAWNS.merge(role + ":" + result, 1, Integer::sum);
            }
            return null;
        });
        rec("spawn-results", new LinkedHashMap<>(SPAWNS));
        if (refs.size() != count) throw new IllegalStateException("Spawned " + refs.size() + " of " + count);
        boolean invulnerable = Boolean.getBoolean("ai.hordeInvulnerable");
        if (invulnerable) on(() -> { for (var ref : refs) st.ensureComponent(ref, Invulnerable.getComponentType()); return null; });
        String repulsionId = System.getProperty("ai.hordeRepulsion", "");
        if (!repulsionId.isEmpty()) {
            var rc = com.hypixel.hytale.server.core.modules.entity.repulsion.RepulsionConfig.getAssetMap().getAsset(repulsionId);
            if (rc == null) throw new IllegalStateException("Unknown RepulsionConfig " + repulsionId);
            on(() -> { for (var ref : refs) st.addComponent(ref, com.hypixel.hytale.server.core.modules.entity.repulsion.Repulsion.getComponentType(), new com.hypixel.hytale.server.core.modules.entity.repulsion.Repulsion(rc)); return null; });
        }
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("invulnerable", invulnerable);
        settings.put("role", role);
        settings.put("count", count);
        settings.put("distance", distance);
        settings.put("loadPad", Integer.getInteger("ai.loadPad", 0));
        settings.put("zOffset", Integer.getInteger("ai.hordeZOffset", 0));
        settings.put("xOffset", Integer.getInteger("ai.hordeXOffset", 0));
        settings.put("repulsion", repulsionId);
        settings.put("hotRadius", on(() -> player.getChunkTracker().getMaxHotLoadedRadius()));
        rec("horde-settings", settings);
        rec("horde-spawned", on(() -> hordeState(refs)));
        sleep(Integer.getInteger("ai.hordeWarmupMs", 10000));
        rec("horde-before", on(() -> hordeState(refs)));
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        if (!threads.isThreadCpuTimeEnabled()) threads.setThreadCpuTimeEnabled(true);
        if (!threads.isThreadAllocatedMemoryEnabled()) threads.setThreadAllocatedMemoryEnabled(true);
        var system = (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        long worldThread = on(() -> Thread.currentThread().threadId());
        Map<Long, Long> threadCpu0 = new java.util.HashMap<>();
        for (long id : threads.getAllThreadIds()) threadCpu0.put(id, threads.getThreadCpuTime(id));
        long cpu0 = threads.getThreadCpuTime(worldThread), process0 = system.getProcessCpuTime();
        long alloc0 = threads.getThreadAllocatedBytes(worldThread), allocAll0 = threads.getTotalThreadAllocatedBytes();
        long ticks0 = Stats.ticks.get(), busy0 = Stats.tickNanos.get(), wall0 = System.nanoTime();
        long windowStartMs = System.currentTimeMillis();
        Object countersBefore = refixesPatchCounters();
        var gcBeans = java.lang.management.ManagementFactory.getGarbageCollectorMXBeans();
        long gc0 = gcBeans.stream().mapToLong(b -> Math.max(0, b.getCollectionTime())).sum();
        long gcCount0 = gcBeans.stream().mapToLong(b -> Math.max(0, b.getCollectionCount())).sum();
        long heap0 = java.lang.management.ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
        on(() -> { Stats.aggRoleTicks.reset(); Stats.aggRoleDt.reset(); Stats.worldDt.reset(); Stats.maxTickNanos.set(0); Stats.SLOW.clear(); Stats.ttN = 0; Stats.aggregate = true; return null; });
        List<Map<String, Object>> mid = new ArrayList<>();
        int quarters = Integer.getInteger("ai.hordeQuarters", 4);
        int sliceMs = Integer.getInteger("ai.sliceMs", 1000);
        int slicesPerQuarter = Math.max(1, duration / quarters / sliceMs);
        List<Map<String, Object>> slices = new ArrayList<>();
        long[] sPrev = {threads.getThreadCpuTime(worldThread), threads.getThreadAllocatedBytes(worldThread), Stats.ticks.get(), system.getProcessCpuTime(), procStatBusy()};
        for (int s = 0; s < quarters; s++) {
            for (int k = 0; k < slicesPerQuarter; k++) {
                sleep(sliceMs);
                long[] now = {threads.getThreadCpuTime(worldThread), threads.getThreadAllocatedBytes(worldThread), Stats.ticks.get(), system.getProcessCpuTime(), procStatBusy()};
                long dt = now[2] - sPrev[2];
                Map<String, Object> sl = new LinkedHashMap<>();
                sl.put("ticks", dt);
                sl.put("cpuMsPerTick", dt == 0 ? null : (now[0] - sPrev[0]) / 1e6 / dt);
                sl.put("allocPerTick", dt == 0 ? null : (now[1] - sPrev[1]) / (double) dt);

                sl.put("foreignCores", Math.round(((now[4] - sPrev[4]) / 100.0 - (now[3] - sPrev[3]) / 1e9) / (sliceMs / 1000.0) * 100) / 100.0);
                slices.add(sl);
                sPrev = now;
            }
            mid.add(on(() -> hordeState(refs)));
        }
        Map<String, Object> after = on(() -> { Stats.aggregate = false; return hordeState(refs); });
        Map<String, Object> tickTiming = tickTiming();
        long roleTicks = Stats.aggRoleTicks.sum();
        double roleDt = Stats.aggRoleDt.sum(), nativeDt = Stats.worldDt.sum();
        long cpu1 = threads.getThreadCpuTime(worldThread), process1 = system.getProcessCpuTime();
        long alloc1 = threads.getThreadAllocatedBytes(worldThread), allocAll1 = threads.getTotalThreadAllocatedBytes();
        long gc1 = gcBeans.stream().mapToLong(b -> Math.max(0, b.getCollectionTime())).sum();
        long gcCount1 = gcBeans.stream().mapToLong(b -> Math.max(0, b.getCollectionCount())).sum();
        Map<String, Double> byGroup = new java.util.TreeMap<>();
        for (long id : threads.getAllThreadIds()) {
            long c1 = threads.getThreadCpuTime(id);
            if (c1 < 0) continue;
            long d = c1 - threadCpu0.getOrDefault(id, 0L);
            var info = threads.getThreadInfo(id);
            if (info == null || d < 0) continue;
            String name = info.getThreadName().replaceAll("[-# ]*[0-9]+$", "").replaceAll("[0-9]+", "N");
            if (id == worldThread) name = "WORLD:" + name;
            byGroup.merge(name, d / 1e9, Double::sum);
        }
        List<Map.Entry<String, Double>> top = new ArrayList<>(byGroup.entrySet());
        top.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        Map<String, Object> threadTop = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(8, top.size()); i++) threadTop.put(top.get(i).getKey(), Math.round(top.get(i).getValue() * 1000) / 1000.0);
        long ticks = Stats.ticks.get() - ticks0, busy = Stats.tickNanos.get() - busy0;
        double wallSeconds = (System.nanoTime() - wall0) / 1e9;
        long windowEndMs = System.currentTimeMillis();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("role", role);
        result.put("windowStartEpochMs", windowStartMs);
        result.put("windowEndEpochMs", windowEndMs);
        result.put("requestedNpcs", count);
        result.put("requestedChunkDistance", distance);
        result.put("measurementSeconds", wallSeconds);
        result.put("worldTicks", ticks);
        result.put("achievedTps", ticks / wallSeconds);
        result.put("worldCpuSeconds", (cpu1 - cpu0) / 1e9);
        result.put("processCpuSeconds", (process1 - process0) / 1e9);
        result.put("worldCpuMsPerTick", (cpu1 - cpu0) / 1e6 / ticks);
        result.put("worldBusyMsPerTick", busy / 1e6 / ticks);
        result.put("wallMsPerTick", wallSeconds * 1e3 / ticks);
        result.put("worldAllocBytes", alloc1 - alloc0);
        result.put("worldAllocBytesPerTick", (alloc1 - alloc0) / (double) ticks);
        result.put("processAllocBytesPerTick", (allocAll1 - allocAll0) / (double) ticks);
        result.put("gcCount", gcCount1 - gcCount0);
        result.put("gcMillisWindow", gc1 - gc0);
        result.put("refixesPatchCountersBefore", countersBefore);
        result.put("refixesPatchCounters", refixesPatchCounters());
        result.put("heapBeforeBytes", heap0);
        result.put("heapAfterBytes", java.lang.management.ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
        result.put("gcMillis", gc1 - gc0);
        result.put("hostLoadAverage", system.getSystemLoadAverage());
        result.put("threadCpuSecondsTop", threadTop);
        result.put("threadCpuSeconds", byGroup);
        result.put("slices", slices);
        result.put("stateAfter", after);
        result.put("stateDuringQuarters", mid);
        result.put("roleTicks", roleTicks);
        result.put("roleTicksPerNpcPerSecond", roleTicks / (double) count / wallSeconds);
        result.put("simulatedSecondsPerNpc", roleDt / count);
        result.put("nativeWorldSeconds", nativeDt);
        result.put("simulatedToNativeRatio", nativeDt <= 0 ? -1 : roleDt / count / nativeDt);
        result.put("hotRadiusAfter", on(() -> player.getChunkTracker().getMaxHotLoadedRadius()));
        result.put("maxTickMs", Stats.maxTickNanos.get() / 1e6);
        result.put("slowTicksOver33ms", new ArrayList<>(Stats.SLOW).toString());
        result.put("tickTiming", tickTiming);
        if (((Integer) after.get("valid")) != count) throw new IllegalStateException("NPC count changed during measurement");
        rec("horde-measurement", result);
    }

    static void spawnChange() throws Exception {
        int r = Integer.getInteger("ai.scRadius", 5);
        long window = Long.getLong("ai.scWindowMs", 30000L);
        String key = System.getProperty("ai.scSpawn", "Spawns_Zone1_Plains_Animal");
        var worlds = new ArrayList<>(Universe.get().getWorlds().values());
        List<CompletableFuture<?>> fs = new ArrayList<>();
        for (World x : worlds) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    fs.add(x.getChunkStore().getChunkReferenceAsync(ChunkUtil.indexChunk(dx, dz), GetChunkFlags.SET_TICKING));
                }
            }
        }
        CompletableFuture.allOf(fs.toArray(new CompletableFuture[0])).get(300, TimeUnit.SECONDS);
        sleep(Long.getLong("ai.scSettleMs", 15000L));
        var map = com.hypixel.hytale.server.spawning.assets.spawns.config.WorldNPCSpawn.getAssetMap();
        Path path = map.getPath(key);
        String pack = map.getAssetPack(key);
        if (path == null || pack == null) throw new IllegalStateException("no path or pack for " + key + ": " + path + " " + pack);
        var store = com.hypixel.hytale.assetstore.AssetRegistry.getAssetStore(com.hypixel.hytale.server.spawning.assets.spawns.config.WorldNPCSpawn.class);
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        if (!threads.isThreadCpuTimeEnabled()) threads.setThreadCpuTimeEnabled(true);
        var system = (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        Map<Long, Long> world0 = worldThreadCpu(threads);
        long proc0 = system.getProcessCpuTime(), alloc0 = threads.getTotalThreadAllocatedBytes(), t0 = System.nanoTime();
        long[] prev = {system.getProcessCpuTime(), procStatBusy()};
        store.loadAssetsFromPaths(pack, List.of(path));
        long reloadNs = System.nanoTime() - t0;
        List<Map<String, Object>> slices = new ArrayList<>();
        while (System.nanoTime() - t0 < window * 1_000_000L) {
            sleep(1000);
            long[] now = {system.getProcessCpuTime(), procStatBusy()};
            Map<String, Object> sl = new LinkedHashMap<>();
            sl.put("ticks", 1);
            sl.put("processCores", Math.round((now[0] - prev[0]) / 1e7) / 100.0);
            sl.put("foreignCores", Math.round(((now[1] - prev[1]) / 100.0 - (now[0] - prev[0]) / 1e9) * 100) / 100.0);
            slices.add(sl);
            prev = now;
        }
        long proc1 = system.getProcessCpuTime(), alloc1 = threads.getTotalThreadAllocatedBytes();
        Map<Long, Long> world1 = worldThreadCpu(threads);
        long worldNs = 0;
        for (var e : world1.entrySet()) worldNs += e.getValue() - world0.getOrDefault(e.getKey(), 0L);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("worlds", worlds.size());
        m.put("chunksRequested", fs.size());
        m.put("worldThreads", world1.size());
        m.put("spawnFile", key);
        m.put("spawnPath", path.toString());
        m.put("reloadMs", reloadNs / 1e6);
        m.put("windowSeconds", (System.nanoTime() - t0) / 1e9);
        m.put("processCpuSeconds", (proc1 - proc0) / 1e9);
        m.put("worldCpuSeconds", worldNs / 1e9);
        m.put("processAllocBytes", alloc1 - alloc0);
        m.put("slices", slices);
        m.put("refixesPatchCounters", refixesPatchCounters());
        rec("spawnchange", m);
    }

    static Map<Long, Long> worldThreadCpu(com.sun.management.ThreadMXBean threads) {
        Map<Long, Long> out = new java.util.HashMap<>();
        for (var info : threads.getThreadInfo(threads.getAllThreadIds())) {
            if (info == null || !info.getThreadName().startsWith("WorldThread")) continue;
            long c = threads.getThreadCpuTime(info.getThreadId());
            if (c >= 0) out.put(info.getThreadId(), c);
        }
        return out;
    }

    static long procStatBusy() {
        try {
            long sum = 0;
            for (String line : Files.readAllLines(Path.of("/proc/stat"))) {
                if (!line.startsWith("cpu") || line.startsWith("cpu ")) continue;
                String[] f = line.trim().split("\\s+");
                int c = Integer.parseInt(f[0].substring(3));
                if (!((c >= 8 && c <= 15) || (c >= 24 && c <= 31))) continue;
                for (int i = 1; i <= 8; i++) if (i != 4 && i != 5) sum += Long.parseLong(f[i]);
            }
            return sum;
        } catch (Exception e) {
            return -1;
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void rec(String name, Map<String, Object> values) {
        String s = "{\"case\":\"" + name + "\",\"data\":" + json(values) + "}";
        OUT.add(s);
        System.out.println("[AiProbe] " + s);
    }

    static String json(Object v) {
        if (v instanceof Map<?, ?> m) {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<?, ?> e : m.entrySet()) parts.add("\"" + e.getKey() + "\":" + json(e.getValue()));
            return "{" + String.join(",", parts) + "}";
        }
        if (v instanceof java.util.Collection<?> c) {
            List<String> parts = new ArrayList<>();
            for (Object o : c) parts.add(json(o));
            return "[" + String.join(",", parts) + "]";
        }
        if (v instanceof Boolean || v instanceof Number) {
            if (v instanceof Double d && (d.isNaN() || d.isInfinite())) return "null";
            return v.toString();
        }
        return "\"" + String.valueOf(v).replace("\"", "'").replace("\\", "/") + "\"";
    }

    private static Object refixesPatchCounters() {
        try {
            Class<?> c = Class.forName("cc.irori.refixes.early.util.PatchCounters", true, Driver.class.getClassLoader());
            if (!c.getField("ENABLED").getBoolean(null)) return "disabled";
            Map<String, Object> out = new java.util.LinkedHashMap<>();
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
