package cc.irori.refixes.early.util;

import cc.irori.refixes.early.EarlyOptions;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.storage.IChunkLoader;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class ChunkStreamingCaps {
    private static final Map<ChunkTracker, Integer> APPLIED = Collections.synchronizedMap(new WeakHashMap<>());

    private ChunkStreamingCaps() {}

    public static int maxSectionsPerTick(IChunkLoader loader) {
        return loader instanceof IChunkLoader.Cubic
                ? EarlyOptions.MAX_SECTIONS_PER_TICK_CUBIC.get()
                : EarlyOptions.MAX_SECTIONS_PER_TICK.get();
    }

    public static void applyMaxSectionsPerTick(ChunkTracker tracker, IChunkLoader loader) {
        Integer applied = APPLIED.get(tracker);
        if (applied != null && tracker.getMaxSectionsPerTick() != applied) return;
        int cap = maxSectionsPerTick(loader);
        tracker.setMaxSectionsPerTick(cap);
        APPLIED.put(tracker, cap);
    }
}
