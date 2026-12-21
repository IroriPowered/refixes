package cc.irori.refixes.config.impl;

import cc.irori.refixes.config.Configuration;
import cc.irori.refixes.config.ConfigurationKey;
import cc.irori.refixes.config.field.ConfigField;
import cc.irori.refixes.early.OutgoingQueueLimits;
import cc.irori.refixes.early.QuicInitialCongestionWindow;

public class EarlyConfig extends Configuration<EarlyConfig> {

    public static final ConfigurationKey<EarlyConfig, Integer> MAX_SECTIONS_PER_SECOND =
            new ConfigurationKey<>("MaxSectionsPerSecond", ConfigField.INTEGER, 360);
    public static final ConfigurationKey<EarlyConfig, Integer> MAX_SECTIONS_PER_SECOND_LAN =
            new ConfigurationKey<>("MaxSectionsPerSecondLan", ConfigField.INTEGER, 1280);
    public static final ConfigurationKey<EarlyConfig, Integer> MAX_SECTIONS_PER_SECOND_LOCAL =
            new ConfigurationKey<>("MaxSectionsPerSecondLocal", ConfigField.INTEGER, 2560);
    public static final ConfigurationKey<EarlyConfig, Integer> MAX_SECTIONS_PER_TICK =
            new ConfigurationKey<>("MaxSectionsPerTick", ConfigField.INTEGER, 40);
    public static final ConfigurationKey<EarlyConfig, Integer> MAX_SECTIONS_PER_TICK_CUBIC =
            new ConfigurationKey<>("MaxSectionsPerTickCubic", ConfigField.INTEGER, 120);
    public static final ConfigurationKey<EarlyConfig, Integer> ADAPTIVE_MIN_SECTIONS_PER_SECOND =
            new ConfigurationKey<>("AdaptiveMinSectionsPerSecond", ConfigField.INTEGER, 120);
    public static final ConfigurationKey<EarlyConfig, Integer> ADAPTIVE_INITIAL_SECTIONS_PER_SECOND =
            new ConfigurationKey<>("AdaptiveInitialSectionsPerSecond", ConfigField.INTEGER, 360);
    public static final ConfigurationKey<EarlyConfig, Integer> ADAPTIVE_MAX_SECTIONS_PER_SECOND =
            new ConfigurationKey<>("AdaptiveMaxSectionsPerSecond", ConfigField.INTEGER, 2400);
    public static final ConfigurationKey<EarlyConfig, Integer> ADAPTIVE_MAX_SECTIONS_PER_TICK =
            new ConfigurationKey<>("AdaptiveMaxSectionsPerTick", ConfigField.INTEGER, 80);
    public static final ConfigurationKey<EarlyConfig, Integer> ADAPTIVE_BUSY_TICK_THRESHOLD_MS =
            new ConfigurationKey<>("AdaptiveBusyTickThresholdMs", ConfigField.INTEGER, 25);
    public static final ConfigurationKey<EarlyConfig, Boolean> VANILLA_KEEP_SPAWN_LOADED =
            new ConfigurationKey<>("VanillaKeepSpawnLoaded", ConfigField.BOOLEAN, true);
    public static final ConfigurationKey<EarlyConfig, Integer> UNLOAD_DISTANCE_OFFSET =
            new ConfigurationKey<>("UnloadDistanceOffset", ConfigField.INTEGER, 4);
    public static final ConfigurationKey<EarlyConfig, Integer> CUBIC_VERTICAL_RADIUS =
            new ConfigurationKey<>("CubicVerticalRadius", ConfigField.INTEGER, 4);
    public static final ConfigurationKey<EarlyConfig, Integer> GENERATOR_BUFFER_RADIUS =
            new ConfigurationKey<>("GeneratorBufferRadius", ConfigField.INTEGER, 16);
    public static final ConfigurationKey<EarlyConfig, Integer> GENERATOR_BUFFER_MAX_MIB =
            new ConfigurationKey<>("GeneratorBufferMaxMiB", ConfigField.INTEGER, 16);
    public static final ConfigurationKey<EarlyConfig, Integer> GENERATOR_BUFFER_BIOME_PERCENT =
            new ConfigurationKey<>("GeneratorBufferBiomePercent", ConfigField.INTEGER, 32);
    public static final ConfigurationKey<EarlyConfig, Integer> WORLD_MAP_LOOKAHEAD_CHUNKS =
            new ConfigurationKey<>("WorldMapLookaheadChunks", ConfigField.INTEGER, 0);
    public static final ConfigurationKey<EarlyConfig, Integer> TICK_WAIT_RECOVERY_TICKS =
            new ConfigurationKey<>("TickWaitRecoveryTicks", ConfigField.INTEGER, 0);

    public static final ConfigurationKey<EarlyConfig, Integer> PATHFINDING_MAX_PATH_LENGTH =
            new ConfigurationKey<>("PathfindingMaxPathLength", ConfigField.INTEGER, 200);
    public static final ConfigurationKey<EarlyConfig, Integer> PATHFINDING_OPEN_NODES_LIMIT =
            new ConfigurationKey<>("PathfindingOpenNodesLimit", ConfigField.INTEGER, 200);
    public static final ConfigurationKey<EarlyConfig, Integer> PATHFINDING_TOTAL_NODES_LIMIT =
            new ConfigurationKey<>("PathfindingTotalNodesLimit", ConfigField.INTEGER, 900);
    public static final ConfigurationKey<EarlyConfig, Integer> PATHFINDING_MAX_NEW_SEARCHES_PER_TICK =
            new ConfigurationKey<>("PathfindingMaxNewSearchesPerTick", ConfigField.INTEGER, 8);
    public static final ConfigurationKey<EarlyConfig, Integer> PATHFINDING_MAX_NODE_EXPANSIONS_PER_TICK =
            new ConfigurationKey<>("PathfindingMaxNodeExpansionsPerTick", ConfigField.INTEGER, 600);

    public static final ConfigurationKey<EarlyConfig, Integer> SHUTDOWN_SAVE_TIMEOUT_SECONDS =
            new ConfigurationKey<>("ShutdownSaveTimeoutSeconds", ConfigField.INTEGER, 10);
    public static final ConfigurationKey<EarlyConfig, Integer> BACKGROUND_SAVE_WAIT_SECONDS =
            new ConfigurationKey<>("BackgroundSaveWaitSeconds", ConfigField.INTEGER, 5);
    public static final ConfigurationKey<EarlyConfig, String> EXTERNAL_AUTH_FILE =
            new ConfigurationKey<>("ExternalAuthFile", ConfigField.STRING, "");

    public static final ConfigurationKey<EarlyConfig, Long> OUTGOING_QUEUE_MAX_BYTES =
            new ConfigurationKey<>("OutgoingQueueMaxBytes", ConfigField.LONG, OutgoingQueueLimits.DEFAULT.maxBytes());
    public static final ConfigurationKey<EarlyConfig, Integer> OUTGOING_QUEUE_MAX_PACKETS = new ConfigurationKey<>(
            "OutgoingQueueMaxPackets", ConfigField.INTEGER, OutgoingQueueLimits.DEFAULT.maxPackets());
    public static final ConfigurationKey<EarlyConfig, Long> OUTGOING_QUEUE_BROADCAST_WAIT_MS = new ConfigurationKey<>(
            "OutgoingQueueBroadcastWaitMs", ConfigField.LONG, OutgoingQueueLimits.DEFAULT.broadcastWaitMs());
    public static final ConfigurationKey<EarlyConfig, Long> OUTGOING_QUEUE_BROADCAST_STALL_MS = new ConfigurationKey<>(
            "OutgoingQueueBroadcastStallMs", ConfigField.LONG, OutgoingQueueLimits.DEFAULT.broadcastStallMs());

    public static final ConfigurationKey<EarlyConfig, Integer> QUIC_INITIAL_CONGESTION_WINDOW_PACKETS =
            new ConfigurationKey<>(QuicInitialCongestionWindow.KEY, ConfigField.INTEGER, 0);

    private static final EarlyConfig INSTANCE = new EarlyConfig();

    public EarlyConfig() {
        register(
                MAX_SECTIONS_PER_SECOND,
                MAX_SECTIONS_PER_SECOND_LAN,
                MAX_SECTIONS_PER_SECOND_LOCAL,
                MAX_SECTIONS_PER_TICK,
                MAX_SECTIONS_PER_TICK_CUBIC,
                ADAPTIVE_MIN_SECTIONS_PER_SECOND,
                ADAPTIVE_INITIAL_SECTIONS_PER_SECOND,
                ADAPTIVE_MAX_SECTIONS_PER_SECOND,
                ADAPTIVE_MAX_SECTIONS_PER_TICK,
                ADAPTIVE_BUSY_TICK_THRESHOLD_MS,
                VANILLA_KEEP_SPAWN_LOADED,
                UNLOAD_DISTANCE_OFFSET,
                CUBIC_VERTICAL_RADIUS,
                GENERATOR_BUFFER_RADIUS,
                GENERATOR_BUFFER_MAX_MIB,
                GENERATOR_BUFFER_BIOME_PERCENT,
                WORLD_MAP_LOOKAHEAD_CHUNKS,
                TICK_WAIT_RECOVERY_TICKS,
                PATHFINDING_MAX_PATH_LENGTH,
                PATHFINDING_OPEN_NODES_LIMIT,
                PATHFINDING_TOTAL_NODES_LIMIT,
                PATHFINDING_MAX_NEW_SEARCHES_PER_TICK,
                PATHFINDING_MAX_NODE_EXPANSIONS_PER_TICK,
                SHUTDOWN_SAVE_TIMEOUT_SECONDS,
                BACKGROUND_SAVE_WAIT_SECONDS,
                EXTERNAL_AUTH_FILE,
                OUTGOING_QUEUE_MAX_BYTES,
                OUTGOING_QUEUE_MAX_PACKETS,
                OUTGOING_QUEUE_BROADCAST_WAIT_MS,
                OUTGOING_QUEUE_BROADCAST_STALL_MS,
                QUIC_INITIAL_CONGESTION_WINDOW_PACKETS);
    }

    public static EarlyConfig get() {
        return INSTANCE;
    }
}
