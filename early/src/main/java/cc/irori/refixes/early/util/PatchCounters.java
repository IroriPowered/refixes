package cc.irori.refixes.early.util;

import cc.irori.refixes.early.EarlyOptions;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;

public final class PatchCounters {

    public static final boolean ENABLED = EarlyOptions.patchCountersEnabled();

    public static final String OFF_MESSAGE =
            "off. Set Mixins.Diagnostics.PatchCounters to true in Refixes.json and restart the server.";

    public static final Counter SPAWN_MANAGER_RECALC = new Counter(
            "SpawnManagerRecalc", "MixinWorldSpawnManager", "recalculations requested", "merged or skipped");
    public static final Counter REPULSION_TICKER =
            new Counter("RepulsionTicker", "MixinRepulsionTicker", "result lists needed", "reused from pool");
    public static final Counter REPULSION_NEIGHBORS = new Counter(
            "RepulsionNeighbors", "MixinRepulsionNeighbors", "neighbor searches", "collected without sorting");
    public static final Counter DEFAULT_MOVEMENT_RESISTANCE = new Counter(
            "DefaultMovementResistance",
            "MixinDefaultMovementResistance",
            "default resistance lookups",
            "shared config returned");
    public static final Counter FLOCK_SENSOR_GATE = new Counter(
            "FlockSensorGate", "MixinFlockSensorGate", "flock join searches", "skipped with no in-range nonmember");
    public static final Counter GENERATOR_ALLOCATIONS = new Counter(
            "GeneratorAllocations",
            "MixinCountedPixelContainerSingleton",
            "single-biome lists needed",
            "cached list reused");
    public static final Counter GENERATOR_BUFFER_CAPACITY = new Counter(
            "GeneratorBufferCapacity",
            "MixinGeneratorBufferCapacity",
            "generator buffers sized",
            "2D buffer capacity raised");
    public static final Counter CODEC_METADATA =
            new Counter("CodecMetadata", "MixinCodecMetadata", "codec contexts created", "metadata maps shared");
    public static final Counter WORLD_MAP_EXISTING_TERRAIN = new Counter(
            "WorldMapExistingTerrain",
            "MixinWorldMapTrackerMissingTerrainV08",
            "map image requests",
            "answered as missing terrain");
    public static final Counter ASSET_PART_SNAPSHOT_SHARING = new Counter(
            "AssetPartSnapshotSharing", "MixinPacketHandlerAssetParts", "asset parts sent", "shared snapshot reused");
    public static final Counter CUBIC_VERTICAL_RADIUS = new Counter(
            "CubicVerticalRadius",
            "MixinChunkTrackerVerticalRadius",
            "tracker ticks with a vertical limit",
            "sphere cells skipped");
    public static final Counter EFFECT_REFRESH_SYNC =
            new Counter("EffectRefreshSync", "MixinEffectRefreshSync", "effect refreshes", "refreshes not sent");
    public static final Counter ENTITY_UPDATE_REUSE =
            new Counter("EntityUpdateReuse", "MixinEntityViewerReuse", "entity updates queued", "reused from pool");
    public static final Counter TICK_WAIT = new Counter("TickWait", "MixinTickSleep", "wait spins", "short sleeps");
    public static final Counter PATHFINDING_LIMITS =
            new Counter("PathfindingLimits", "MixinAStarLimits", "path searches", "searches with lowered limits");
    public static final Counter CHUNK_SAVE_QUEUE_ORDER = new Counter(
            "ChunkSaveQueueOrder", "MixinChunkSaveQueueOrder", "save queue requests", "queued behind waiting columns");

    private static final List<Counter> COUNTERS = List.of(
            SPAWN_MANAGER_RECALC,
            REPULSION_TICKER,
            REPULSION_NEIGHBORS,
            DEFAULT_MOVEMENT_RESISTANCE,
            FLOCK_SENSOR_GATE,
            GENERATOR_ALLOCATIONS,
            GENERATOR_BUFFER_CAPACITY,
            CODEC_METADATA,
            ASSET_PART_SNAPSHOT_SHARING,
            EFFECT_REFRESH_SYNC,
            ENTITY_UPDATE_REUSE,
            WORLD_MAP_EXISTING_TERRAIN,
            CUBIC_VERTICAL_RADIUS,
            TICK_WAIT,
            PATHFINDING_LIMITS,
            CHUNK_SAVE_QUEUE_ORDER);

    private PatchCounters() {}

    public static List<Snapshot> snapshot() {
        return COUNTERS.stream().map(Counter::snapshot).toList();
    }

    public record Snapshot(
            String key, boolean enabled, String reachedLabel, long reached, String effectLabel, long effect) {

        public String counts() {
            return reachedLabel + " " + reached + ", " + effectLabel + " " + effect;
        }
    }

    public static final class Counter {

        private final String key;
        private final String mixin;
        private final String reachedLabel;
        private final String effectLabel;
        private final LongAdder reached = new LongAdder();
        private final LongAdder effect = new LongAdder();

        private Counter(String key, String mixin, String reachedLabel, String effectLabel) {
            this.key = key;
            this.mixin = mixin;
            this.reachedLabel = reachedLabel;
            this.effectLabel = effectLabel;
        }

        public void countReached() {
            reached.increment();
        }

        public void countEffect() {
            effect.increment();
        }

        private Snapshot snapshot() {
            long effectCount = effect.sum();
            return new Snapshot(
                    key, EarlyOptions.isMixinEnabled(mixin), reachedLabel, reached.sum(), effectLabel, effectCount);
        }
    }
}
