package cc.irori.refixes.early;

import cc.irori.refixes.early.util.AdaptivePacing;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public final class EarlyOptions {

    public static final String REQUIRED_HYINIT = "0.6.0";

    private static boolean available = false;
    private static final String MIXIN_SELECTION_PROPERTY = "cc.irori.refixes.early.enabledMixins";
    private static final String PATCH_COUNTERS_PROPERTY = "cc.irori.refixes.early.patchCounters";
    private static final String VERSION_GATE_PROPERTY = "cc.irori.refixes.early.versionGate";
    private static final String CHANGED_SWITCHES_PROPERTY = "cc.irori.refixes.early.changedSwitches";
    private static final String SKIPPED_SWITCHES_PROPERTY = "cc.irori.refixes.early.skippedSwitches";
    private static final String STARTUP_NOTES_PROPERTY = "cc.irori.refixes.early.startupNotes";

    private record MixinSelection(String encoded, Set<String> mixins) {}

    private static volatile MixinSelection selection = new MixinSelection(null, Set.of());
    private static volatile OutgoingQueueLimits outgoingQueueLimits;
    private static volatile long quicInitialCongestionWindowPackets;
    private static volatile AdaptivePacing.Bounds adaptiveBounds;

    public static final Value<Integer> MAX_SECTIONS_PER_SECOND = new Value<>(360);
    public static final Value<Integer> MAX_SECTIONS_PER_SECOND_LAN = new Value<>(1280);
    public static final Value<Integer> MAX_SECTIONS_PER_SECOND_LOCAL = new Value<>(2560);
    public static final Value<Integer> MAX_SECTIONS_PER_TICK = new Value<>(40);
    public static final Value<Integer> MAX_SECTIONS_PER_TICK_CUBIC = new Value<>(120);
    public static final Value<Integer> ADAPTIVE_MIN_SECTIONS_PER_SECOND = new Value<>(120);
    public static final Value<Integer> ADAPTIVE_INITIAL_SECTIONS_PER_SECOND = new Value<>(360);
    public static final Value<Integer> ADAPTIVE_MAX_SECTIONS_PER_SECOND = new Value<>(2400);
    public static final Value<Integer> ADAPTIVE_MAX_SECTIONS_PER_TICK = new Value<>(80);
    public static final Value<Integer> ADAPTIVE_BUSY_TICK_THRESHOLD_MS = new Value<>(25);
    public static final Value<Integer> CHUNK_UNLOAD_OFFSET = new Value<>(4);
    public static final Value<Integer> CUBIC_VERTICAL_RADIUS = new Value<>(4);
    public static final Value<Integer> GENERATOR_BUFFER_RADIUS = new Value<>(16);
    public static final Value<Integer> GENERATOR_BUFFER_MAX_MIB = new Value<>(16);
    public static final Value<Integer> GENERATOR_BUFFER_BIOME_PERCENT = new Value<>(32);
    public static final Value<Integer> WORLD_MAP_LOOKAHEAD_CHUNKS = new Value<>(0);
    public static final Value<Integer> TICK_WAIT_RECOVERY_TICKS = new Value<>(0);
    public static final Value<Boolean> VANILLA_KEEP_SPAWN_LOADED = new Value<>(true);

    /* Shared Instances */
    public static final Value<Boolean> SHARED_INSTANCES_STORAGE_AVAILABLE = new Value<>(false);
    public static final Value<String[]> SHARED_INSTANCES_INCLUDED_PREFIXES = new Value<>(new String[0]);
    public static final Value<String[]> SHARED_INSTANCES_EXCLUDED_PREFIXES = new Value<>(new String[] {"Portals/"});
    public static final Value<Boolean> SHARED_INSTANCES_RESET_ON_EMPTY = new Value<>(false);

    public static final Value<Integer> PATHFINDING_MAX_PATH_LENGTH = new Value<>(200);
    public static final Value<Integer> PATHFINDING_OPEN_NODES_LIMIT = new Value<>(200);
    public static final Value<Integer> PATHFINDING_TOTAL_NODES_LIMIT = new Value<>(900);
    public static final Value<Integer> PATHFINDING_MAX_NEW_SEARCHES_PER_TICK = new Value<>(8);
    public static final Value<Integer> PATHFINDING_MAX_NODE_EXPANSIONS_PER_TICK = new Value<>(600);
    public static final Value<Integer> SHUTDOWN_SAVE_TIMEOUT_SECONDS = new Value<>(10);
    public static final Value<Integer> BACKGROUND_SAVE_WAIT_SECONDS = new Value<>(5);
    public static final Value<String> EXTERNAL_AUTH_FILE = new Value<>("");

    private EarlyOptions() {}

    static synchronized void initializeOutgoingQueueLimits(JsonObject config) {
        if (outgoingQueueLimits == null) outgoingQueueLimits = OutgoingQueueLimits.fromConfig(config);
    }

    static void setQuicInitialCongestionWindowPackets(long packets) {
        quicInitialCongestionWindowPackets = packets;
    }

    public static long quicInitialCongestionWindowPackets() {
        return quicInitialCongestionWindowPackets;
    }

    public static OutgoingQueueLimits outgoingQueueLimits() {
        OutgoingQueueLimits limits = outgoingQueueLimits;
        return limits != null ? limits : OutgoingQueueLimits.DEFAULT;
    }

    private static AdaptivePacing.Bounds readAdaptiveBounds() {
        Set<String> selected = selectedMixins();
        if (!selected.contains("MixinAdaptiveTracker") || selected.contains("MixinPlayerChunkTrackerSystems"))
            return null;
        int minimum = ADAPTIVE_MIN_SECTIONS_PER_SECOND.get();
        int start = ADAPTIVE_INITIAL_SECTIONS_PER_SECOND.get();
        int maximum = ADAPTIVE_MAX_SECTIONS_PER_SECOND.get();
        int perTick = ADAPTIVE_MAX_SECTIONS_PER_TICK.get();
        int busyMs = ADAPTIVE_BUSY_TICK_THRESHOLD_MS.get();
        return AdaptivePacing.Bounds.valid(minimum, start, maximum, perTick, busyMs)
                ? new AdaptivePacing.Bounds(minimum, start, maximum, perTick, busyMs)
                : null;
    }

    public static AdaptivePacing.Bounds adaptiveBounds() {
        return adaptiveBounds;
    }

    public static void setAvailable(boolean available) {
        adaptiveBounds = available ? readAdaptiveBounds() : null;
        EarlyOptions.available = available;
    }

    public static boolean isAvailable() {
        return available;
    }

    static void setMixinSelection(Set<String> selected) {
        Set<String> immutable = Set.copyOf(selected);
        String encoded = immutable.stream().sorted().collect(Collectors.joining("\n"));
        System.setProperty(MIXIN_SELECTION_PROPERTY, encoded);
        selection = new MixinSelection(encoded, immutable);
    }

    static void clearMixinSelection() {
        adaptiveBounds = null;
        System.clearProperty(MIXIN_SELECTION_PROPERTY);
        System.clearProperty(PATCH_COUNTERS_PROPERTY);
        System.clearProperty(VERSION_GATE_PROPERTY);
        System.clearProperty(CHANGED_SWITCHES_PROPERTY);
        System.clearProperty(SKIPPED_SWITCHES_PROPERTY);
        System.clearProperty(STARTUP_NOTES_PROPERTY);
        selection = new MixinSelection(null, Set.of());
    }

    static void setVersionGate(String state) {
        System.setProperty(VERSION_GATE_PROPERTY, state);
    }

    public static String versionGate() {
        return System.getProperty(VERSION_GATE_PROPERTY);
    }

    static void setChangedSwitches(List<String> switches) {
        System.setProperty(CHANGED_SWITCHES_PROPERTY, String.join("\n", switches));
    }

    public static List<String> changedSwitches() {
        String encoded = System.getProperty(CHANGED_SWITCHES_PROPERTY);
        return encoded == null || encoded.isEmpty() ? List.of() : List.of(encoded.split("\\n"));
    }

    static void setSkippedSwitches(List<String> switches) {
        System.setProperty(SKIPPED_SWITCHES_PROPERTY, String.join("\n", switches));
    }

    public static List<String> skippedSwitches() {
        String encoded = System.getProperty(SKIPPED_SWITCHES_PROPERTY);
        return encoded == null || encoded.isEmpty() ? List.of() : List.of(encoded.split("\\n"));
    }

    static void addStartupNote(String note) {
        String notes = System.getProperty(STARTUP_NOTES_PROPERTY);
        System.setProperty(STARTUP_NOTES_PROPERTY, notes == null ? note : notes + "\n" + note);
    }

    public static List<String> startupNotes() {
        String encoded = System.getProperty(STARTUP_NOTES_PROPERTY);
        return encoded == null || encoded.isEmpty() ? List.of() : List.of(encoded.split("\\n"));
    }

    static void setPatchCounters(boolean enabled) {
        System.setProperty(PATCH_COUNTERS_PROPERTY, Boolean.toString(enabled));
    }

    public static boolean patchCountersEnabled() {
        return Boolean.getBoolean(PATCH_COUNTERS_PROPERTY);
    }

    public static boolean hasMixinSelection() {
        return System.getProperty(MIXIN_SELECTION_PROPERTY) != null;
    }

    public static boolean isMixinEnabled(String simpleName) {
        return simpleName != null && selectedMixins().contains(simpleName);
    }

    public static int enabledMixinCount() {
        return selectedMixins().size();
    }

    public static List<String> enabledMixins() {
        return selectedMixins().stream().sorted().toList();
    }

    private static Set<String> selectedMixins() {
        String encoded = System.getProperty(MIXIN_SELECTION_PROPERTY);
        if (encoded == null) return Set.of();
        MixinSelection current = selection;
        if (!encoded.equals(current.encoded)) {
            Set<String> selected = new HashSet<>();
            for (String mixin : encoded.split("\\n")) {
                if (!mixin.isEmpty()) selected.add(mixin);
            }
            current = new MixinSelection(encoded, Set.copyOf(selected));
            selection = current;
        }
        return current.mixins;
    }

    public static final class Value<T> {

        private final T defaultValue;
        private Supplier<T> supplier = null;

        private Value(T defaultValue) {
            this.defaultValue = defaultValue;
        }

        public void setSupplier(Supplier<T> supplier) {
            this.supplier = supplier;
        }

        public T get() {
            return supplier != null ? supplier.get() : defaultValue;
        }

        public T defaultValue() {
            return defaultValue;
        }
    }
}
