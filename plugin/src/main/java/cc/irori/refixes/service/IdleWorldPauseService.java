package cc.irori.refixes.service;

import cc.irori.refixes.config.impl.IdleWorldPauseConfig;
import cc.irori.refixes.early.accessor.WorldPauseOwnerAccess;
import cc.irori.refixes.jfr.RefixesEvents;
import cc.irori.refixes.util.Early;
import cc.irori.refixes.util.ServiceLoop;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class IdleWorldPauseService {
    private volatile Object owner;
    private final boolean mixinOwner = Early.hasMixins("MixinWorldPauseOwner");
    private final Map<World, Object> claims = Collections.synchronizedMap(new IdentityHashMap<>());
    private volatile ChunkLoaderService chunkLoaderService;
    private ServiceLoop task;
    private AutoCloseable pausedGauge;

    public void setChunkLoaderService(ChunkLoaderService chunkLoaderService) {
        this.chunkLoaderService = chunkLoaderService;
    }

    public void registerService() {
        owner = new Object();
        int interval = Math.max(1000, IdleWorldPauseConfig.get().getValue(IdleWorldPauseConfig.CHECK_INTERVAL_MS));
        task = ServiceLoop.schedule("Idle world pause", this::execute, this::unregisterService, 5000, interval);
        pausedGauge = RefixesEvents.gauge("IdleWorldPause paused worlds", () -> getPausedWorldCount());
    }

    public void unregisterService() {
        Object generation = owner;
        owner = null;
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (mixinOwner) {
            if (Early.isEnabled()) Owned.restore(generation);
        } else {
            restoreClaims(generation);
        }
        if (pausedGauge != null) {
            try {
                pausedGauge.close();
            } catch (Exception ignored) {
            }
            pausedGauge = null;
        }
    }

    private void execute() {
        Set<String> excluded = new HashSet<>();
        for (String name : IdleWorldPauseConfig.get().getValue(IdleWorldPauseConfig.EXCLUDED_WORLDS)) {
            if (name != null) {
                excluded.add(name.toLowerCase(Locale.ROOT));
            }
        }
        Map<String, World> worldsByName = Universe.get().getWorlds();
        Object generation = owner;
        if (!mixinOwner) {
            synchronized (claims) {
                claims.keySet()
                        .removeIf(world -> worldsByName.get(world.getName().toLowerCase(Locale.ROOT)) != world
                                || !world.isPaused());
            }
        }
        ChunkLoaderService chunkLoaders = chunkLoaderService;
        for (World world : worldsByName.values()) {
            if (excluded.contains(world.getName().toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (awaitsRemoval(world) || (chunkLoaders != null && chunkLoaders.hasKeptChunks(world.getName()))) {
                if (generation != null) resume(world, generation);
                continue;
            }
            if (world.isStarted() && world.getPlayerCount() == 0 && !world.isPaused()) {
                try {
                    world.execute(ServiceLoop.guard(task, () -> {
                        if (generation != null
                                && generation == owner
                                && world.getPlayerCount() == 0
                                && !world.isPaused()
                                && !awaitsRemoval(world)) {
                            pause(world, generation);
                            RefixesEvents.action("IdleWorldPause", "paused world '" + world.getName() + "'");
                        }
                    }));
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    private static boolean awaitsRemoval(World world) {
        InstanceWorldConfig instance = InstanceWorldConfig.get(world.getWorldConfig());
        return instance != null && instance.getRemovalConditions().length != 0;
    }

    private void pause(World world, Object generation) {
        if (mixinOwner) {
            Owned.pause(world, generation);
            return;
        }
        world.setPaused(true);
        claims.put(world, generation);
    }

    private void resume(World world, Object generation) {
        if (mixinOwner) {
            Owned.resume(world, generation, task);
            return;
        }
        if (!claims.containsKey(world)) return;
        try {
            world.execute(ServiceLoop.guard(task, () -> {
                if (isPausedBy(world, generation)) {
                    claims.remove(world);
                    world.setPaused(false);
                }
            }));
        } catch (RuntimeException ignored) {
        }
    }

    private void restoreClaims(Object generation) {
        World[] claimed;
        synchronized (claims) {
            claimed = claims.keySet().toArray(World[]::new);
        }
        for (World world : claimed) {
            try {
                world.execute(() -> {
                    if (isPausedBy(world, generation)) world.setPaused(false);
                    claims.remove(world, generation);
                });
            } catch (RuntimeException ignored) {
            }
        }
    }

    private boolean isPausedBy(World world, Object generation) {
        Object claim = claims.get(world);
        if (claim == null) return false;
        if (!world.isPaused()) {
            claims.remove(world, claim);
            return false;
        }
        return generation != null && claim == generation;
    }

    private static final class Owned {
        private static void restore(Object generation) {
            for (World world : Universe.get().getWorlds().values()) {
                if (!(world instanceof WorldPauseOwnerAccess access)) continue;
                try {
                    world.execute(() -> {
                        if (access.refixes$isPausedBy(generation)) access.refixes$setPaused(false, null);
                    });
                } catch (RuntimeException ignored) {
                }
            }
        }

        private static void resume(World world, Object generation, ServiceLoop loop) {
            if (!(world instanceof WorldPauseOwnerAccess access)) return;
            try {
                world.execute(ServiceLoop.guard(loop, () -> {
                    if (access.refixes$isPausedBy(generation)) access.refixes$setPaused(false, null);
                }));
            } catch (RuntimeException ignored) {
            }
        }

        private static void pause(World world, Object generation) {
            if (world instanceof WorldPauseOwnerAccess access) access.refixes$setPaused(true, generation);
        }
    }

    public int getPausedWorldCount() {
        int paused = 0;
        for (World world : Universe.get().getWorlds().values()) {
            if (world.isPaused()) {
                paused++;
            }
        }
        return paused;
    }
}
