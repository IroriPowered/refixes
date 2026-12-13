package cc.irori.refixes.service;

import cc.irori.refixes.config.impl.IdleWorldPauseConfig;
import cc.irori.refixes.early.accessor.WorldPauseOwnerAccess;
import cc.irori.refixes.jfr.RefixesEvents;
import cc.irori.refixes.util.Early;
import cc.irori.refixes.util.ServiceLoop;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class IdleWorldPauseService {

    private volatile Object owner;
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
        if (Early.isEnabled()) Owned.restore(generation);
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
        if (!Early.hasMixins("MixinWorldPauseOwner")) return;
        ChunkLoaderService chunkLoaders = chunkLoaderService;
        for (World world : worldsByName.values()) {
            if (excluded.contains(world.getName().toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (chunkLoaders != null && chunkLoaders.hasKeptChunks(world.getName())) {
                if (generation != null) Owned.resume(world, generation, task);
                continue;
            }
            if (world.isStarted() && world.getPlayerCount() == 0 && !world.isPaused()) {
                try {
                    world.execute(ServiceLoop.guard(task, () -> {
                        if (generation != null
                                && generation == owner
                                && world.getPlayerCount() == 0
                                && !world.isPaused()) {
                            Owned.pause(world, generation);
                            RefixesEvents.action("IdleWorldPause", "paused world '" + world.getName() + "'");
                        }
                    }));
                } catch (RuntimeException ignored) {
                }
            }
        }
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
