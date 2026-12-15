package cc.irori.refixes.early.util;

import static local.hyinit.verify.RegressionRunner.require;

import com.hypixel.hytale.math.iterator.SphereOffsets;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.storage.IChunkLoader;
import java.lang.reflect.Proxy;

public final class ChunkStreamingCapRegression {
    public static void main(String[] args) {
        ChunkTracker tracker = new ChunkTracker(() -> SphereOffsets.build(2));
        ChunkStreamingCaps.applyMaxSectionsPerTick(tracker, loader(IChunkLoader.class));
        require(tracker.getMaxSectionsPerTick() == 40, "first join must apply the cap of the world's storage");
        ChunkStreamingCaps.applyMaxSectionsPerTick(tracker, loader(IChunkLoader.Cubic.class));
        require(tracker.getMaxSectionsPerTick() == 120, "a world change must switch an unchanged cap to the new storage");
        tracker.setMaxSectionsPerTick(7);
        ChunkStreamingCaps.applyMaxSectionsPerTick(tracker, loader(IChunkLoader.class));
        require(tracker.getMaxSectionsPerTick() == 7, "a rate set with /chunk maxsendrate must survive a world change");
    }

    private static IChunkLoader loader(Class<? extends IChunkLoader> type) {
        return (IChunkLoader) Proxy.newProxyInstance(
                ChunkStreamingCapRegression.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, a) -> null);
    }
}
