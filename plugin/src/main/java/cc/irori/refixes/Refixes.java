package cc.irori.refixes;

import cc.irori.refixes.command.ChunkLoaderCommand;
import cc.irori.refixes.command.PatchCountersCommand;
import cc.irori.refixes.component.TickThrottled;
import cc.irori.refixes.config.UnknownConfigKeys;
import cc.irori.refixes.config.impl.AiTickThrottlerConfig;
import cc.irori.refixes.config.impl.ChunkLoaderConfig;
import cc.irori.refixes.config.impl.CompatibilityConfig;
import cc.irori.refixes.config.impl.CorrectnessConfig;
import cc.irori.refixes.config.impl.DiagnosticsConfig;
import cc.irori.refixes.config.impl.EarlyConfig;
import cc.irori.refixes.config.impl.EntityDespawnTimerConfig;
import cc.irori.refixes.config.impl.FeaturesConfig;
import cc.irori.refixes.config.impl.IdlePlayerHandlerConfig;
import cc.irori.refixes.config.impl.IdleWorldPauseConfig;
import cc.irori.refixes.config.impl.PerPlayerHotRadiusConfig;
import cc.irori.refixes.config.impl.RecoveryConfig;
import cc.irori.refixes.config.impl.RefixesConfig;
import cc.irori.refixes.config.impl.RuntimeConfig;
import cc.irori.refixes.config.impl.SharedInstanceConfig;
import cc.irori.refixes.config.impl.TickThrottledCleanupConfig;
import cc.irori.refixes.config.impl.TuningConfig;
import cc.irori.refixes.config.impl.UnknownBlockCleanerConfig;
import cc.irori.refixes.config.impl.WatchdogConfig;
import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.accessor.ChunkGridAccess;
import cc.irori.refixes.early.accessor.ChunkStoreAccess;
import cc.irori.refixes.early.util.PathfindingBudget;
import cc.irori.refixes.early.util.RefixesScheduler;
import cc.irori.refixes.jfr.RefixesEvents;
import cc.irori.refixes.listener.ChunkLoaderWorldListener;
import cc.irori.refixes.listener.CrashRecoveryNotice;
import cc.irori.refixes.listener.SharedInstanceBootUnloader;
import cc.irori.refixes.listener.SharedInstanceStartupReport;
import cc.irori.refixes.listener.UnknownBlockCleaner;
import cc.irori.refixes.service.AiTickThrottlerService;
import cc.irori.refixes.service.ChunkLoaderService;
import cc.irori.refixes.service.IdlePlayerService;
import cc.irori.refixes.service.IdleWorldPauseService;
import cc.irori.refixes.service.PerPlayerHotRadiusService;
import cc.irori.refixes.service.SharedInstanceStorage;
import cc.irori.refixes.service.WatchdogService;
import cc.irori.refixes.system.AiTickThrottlerCleanupSystem;
import cc.irori.refixes.system.AiTickThrottlerClockSystem;
import cc.irori.refixes.system.AiTickThrottlerForcePushSystem;
import cc.irori.refixes.system.ChunkLoaderSectionLifecycleSystem;
import cc.irori.refixes.system.ChunkLoaderSectionSystem;
import cc.irori.refixes.system.CraftingManagerFixSystem;
import cc.irori.refixes.system.EntityDespawnTimerSystem;
import cc.irori.refixes.system.SharedInstanceChunkSaveSkipSystem;
import cc.irori.refixes.system.SharedInstancePersistenceSystem;
import cc.irori.refixes.util.Early;
import cc.irori.refixes.util.EarlyState;
import cc.irori.refixes.util.ExactVersion;
import cc.irori.refixes.util.Logs;
import cc.irori.refixes.version.HytaleVersions;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.event.EventPriority;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.events.RemoveWorldEvent;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.BsonUtil;
import com.hypixel.hytale.sneakythrow.SneakyThrow;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.annotation.Nonnull;

public class Refixes extends JavaPlugin {
    private static final HytaleLogger LOGGER = Logs.logger();

    private static Refixes instance;

    private UnknownConfigKeys.Snapshot startupConfig;
    private final List<String> fixSummary = new ArrayList<>();

    private ComponentType<EntityStore, TickThrottled> tickThrottledComponent;

    private PerPlayerHotRadiusService perPlayerHotRadiusService;
    private WatchdogService watchdogService;
    private IdlePlayerService idlePlayerService;
    private AiTickThrottlerService aiTickThrottler;
    private ChunkLoaderService chunkLoaderService;
    private IdleWorldPauseService idleWorldPauseService;
    private CrashRecoveryNotice crashRecoveryNotice;
    private final java.nio.file.Path dataDirectory;
    private AutoCloseable pathfindingDeferralsGauge;

    public Refixes(@Nonnull JavaPluginInit init) {
        super(init);
        instance = this;
        dataDirectory = init.getDataDirectory();
    }

    @Override
    public CompletableFuture<Void> preLoad() {
        return CompletableFuture.runAsync(SneakyThrow.sneakyRunnable(() -> startupConfig = UnknownConfigKeys.decode(
                dataDirectory.resolve("config.json"), RefixesConfig.get().getCodec())));
    }

    @Override
    protected void setup() {
        if (Early.isEnabled()) EarlyOptions.SHARED_INSTANCES_STORAGE_AVAILABLE.setSupplier(() -> false);
        logEarlyState();
        UnknownConfigKeys.Report report = UnknownConfigKeys.report(startupConfig);
        startupConfig = null;
        java.nio.file.Path pendingNotice = dataDirectory.resolve(CrashRecoveryNotice.PENDING_FILE);
        List<String> restartFilter = CrashRecoveryNotice.pending(pendingNotice, report.restartFilter());
        if (restartFilter != null) {
            crashRecoveryNotice = new CrashRecoveryNotice(restartFilter, pendingNotice);
            crashRecoveryNotice.registerEvents(this);
        }
        if (report.restartFilter() != null && WatchdogConfig.get().getValue(WatchdogConfig.STALL_WORLDS).length == 0) {
            String[] stallWorlds = CrashRecoveryNotice.stallWorlds(report.restartFilter());
            WatchdogConfig.get().setValue(WatchdogConfig.STALL_WORLDS, stallWorlds);
            LOGGER.atWarning().log(
                    "config.json: Runtime.Diagnostics.Watchdog.StallWorlds is now %s from AutoRestartingWorldFilter,"
                            + " so the watchdog keeps logging stalls and thread dumps of those worlds",
                    java.util.Arrays.toString(stallWorlds));
        }
        boolean saved = false;
        try {
            if (!report.typo()) {
                BsonUtil.writeDocument(
                                dataDirectory.resolve("config.json"),
                                RefixesConfig.get().getCodec().encode(RefixesConfig.get(), new ExtraInfo()))
                        .join();
                saved = true;
            }
        } catch (CompletionException e) {
            LOGGER.atWarning().log(
                    "config.json could not be saved. The server continues with the settings already loaded: %s",
                    e.getCause());
        } finally {
            for (String line : report.lines(saved)) LOGGER.atWarning().log("config.json: %s", line);
        }
        PerPlayerHotRadiusService.restoreSavedViewRadius();

        if (Early.isEnabled() && EarlyOptions.hasMixinSelection()) {
            if (EarlyOptions.isMixinEnabled("MixinInstancesPlugin")
                    && !CompatibilityConfig.get().getValue(CompatibilityConfig.EXISTING_SHARED_INSTANCES)) {
                LOGGER.atSevere().log("Mixins.Features.SharedInstances is inactive because"
                        + " Runtime.Compatibility.ExistingSharedInstances is off. Players get their own instance"
                        + " worlds as in Hytale.");
            }
            try {
                registerEarlyOptions();
            } catch (Exception e) {
                LOGGER.atSevere().withCause(e).log(
                        "Failed to pass config values to the early mixins, they will use their default values.");
            }
        }
        if (SharedInstanceConfig.get().getValue(SharedInstanceConfig.RESET_ON_EMPTY)
                && !(Early.isEnabled() && EarlyOptions.isMixinEnabled("MixinInstancesPlugin"))) {
            LOGGER.atWarning().log("Shared instance reset is inactive without Mixins.Features.SharedInstances");
        }

        registerComponents();
        registerFixes();
    }

    @Override
    protected void start() {
        if (perPlayerHotRadiusService != null) {
            perPlayerHotRadiusService.setIdlePlayerService(idlePlayerService);
            perPlayerHotRadiusService.registerService();
        }

        if (idlePlayerService != null) {
            idlePlayerService.registerService();
        }
        if (aiTickThrottler != null) {
            aiTickThrottler.registerService();
        }
        if (idleWorldPauseService != null) {
            idleWorldPauseService.setChunkLoaderService(chunkLoaderService);
            idleWorldPauseService.registerService();
        }
        if (watchdogService != null) {
            watchdogService.registerService();
        }
        if (crashRecoveryNotice != null) {
            crashRecoveryNotice.registerService();
        }
        if (chunkLoaderService != null) {
            Universe.get().getWorlds().values().forEach(chunkLoaderService::loadWorld);
        }
        if (Early.isEnabled()) {
            pathfindingDeferralsGauge =
                    RefixesEvents.gauge("PathfindingBudget deferrals", () -> (double) PathfindingBudget.deferrals());
        }
        RefixesEvents.start(String.valueOf(getManifest().getVersion()));
    }

    @Override
    protected void shutdown() {
        if (Early.isEnabled()) EarlyOptions.SHARED_INSTANCES_STORAGE_AVAILABLE.setSupplier(() -> false);
        UnknownBlockCleaner.shutdown();
        if (chunkLoaderService != null) {
            chunkLoaderService.shutdown(HytaleServer.get().isShuttingDown());
        }
        if (perPlayerHotRadiusService != null) {
            perPlayerHotRadiusService.unregisterService();
        }

        if (idlePlayerService != null) {
            idlePlayerService.unregisterService();
        }
        if (aiTickThrottler != null) {
            aiTickThrottler.unregisterService();
        }
        if (idleWorldPauseService != null) {
            idleWorldPauseService.unregisterService();
        }
        if (watchdogService != null) {
            watchdogService.unregisterService();
        }
        if (pathfindingDeferralsGauge != null) {
            try {
                pathfindingDeferralsGauge.close();
            } catch (Exception ignored) {
            }
            pathfindingDeferralsGauge = null;
        }
        RefixesEvents.stop();
        RefixesScheduler.shutdown();
    }

    private void registerEarlyOptions() {
        EarlyConfig config = EarlyConfig.get();
        SharedInstanceConfig sharedInstanceConfig = SharedInstanceConfig.get();

        EarlyOptions.MAX_SECTIONS_PER_SECOND.setSupplier(() -> config.getValue(EarlyConfig.MAX_SECTIONS_PER_SECOND));
        EarlyOptions.MAX_SECTIONS_PER_SECOND_LAN.setSupplier(
                () -> config.getValue(EarlyConfig.MAX_SECTIONS_PER_SECOND_LAN));
        EarlyOptions.MAX_SECTIONS_PER_SECOND_LOCAL.setSupplier(
                () -> config.getValue(EarlyConfig.MAX_SECTIONS_PER_SECOND_LOCAL));
        EarlyOptions.MAX_SECTIONS_PER_TICK.setSupplier(() -> config.getValue(EarlyConfig.MAX_SECTIONS_PER_TICK));
        EarlyOptions.MAX_SECTIONS_PER_TICK_CUBIC.setSupplier(
                () -> config.getValue(EarlyConfig.MAX_SECTIONS_PER_TICK_CUBIC));
        EarlyOptions.ADAPTIVE_MIN_SECTIONS_PER_SECOND.setSupplier(
                () -> config.getValue(EarlyConfig.ADAPTIVE_MIN_SECTIONS_PER_SECOND));
        EarlyOptions.ADAPTIVE_INITIAL_SECTIONS_PER_SECOND.setSupplier(
                () -> config.getValue(EarlyConfig.ADAPTIVE_INITIAL_SECTIONS_PER_SECOND));
        EarlyOptions.ADAPTIVE_MAX_SECTIONS_PER_SECOND.setSupplier(
                () -> config.getValue(EarlyConfig.ADAPTIVE_MAX_SECTIONS_PER_SECOND));
        EarlyOptions.ADAPTIVE_MAX_SECTIONS_PER_TICK.setSupplier(
                () -> config.getValue(EarlyConfig.ADAPTIVE_MAX_SECTIONS_PER_TICK));
        EarlyOptions.ADAPTIVE_BUSY_TICK_THRESHOLD_MS.setSupplier(
                () -> config.getValue(EarlyConfig.ADAPTIVE_BUSY_TICK_THRESHOLD_MS));
        EarlyOptions.CHUNK_UNLOAD_OFFSET.setSupplier(() -> config.getValue(EarlyConfig.UNLOAD_DISTANCE_OFFSET));
        EarlyOptions.CUBIC_VERTICAL_RADIUS.setSupplier(() -> config.getValue(EarlyConfig.CUBIC_VERTICAL_RADIUS));
        EarlyOptions.GENERATOR_BUFFER_RADIUS.setSupplier(() -> config.getValue(EarlyConfig.GENERATOR_BUFFER_RADIUS));
        EarlyOptions.GENERATOR_BUFFER_MAX_MIB.setSupplier(() -> config.getValue(EarlyConfig.GENERATOR_BUFFER_MAX_MIB));
        EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.setSupplier(
                () -> config.getValue(EarlyConfig.GENERATOR_BUFFER_BIOME_PERCENT));
        EarlyOptions.WORLD_MAP_LOOKAHEAD_CHUNKS.setSupplier(
                () -> config.getValue(EarlyConfig.WORLD_MAP_LOOKAHEAD_CHUNKS));
        EarlyOptions.TICK_WAIT_RECOVERY_TICKS.setSupplier(() -> config.getValue(EarlyConfig.TICK_WAIT_RECOVERY_TICKS));
        EarlyOptions.VANILLA_KEEP_SPAWN_LOADED.setSupplier(
                () -> config.getValue(EarlyConfig.VANILLA_KEEP_SPAWN_LOADED));

        EarlyOptions.SHARED_INSTANCES_INCLUDED_PREFIXES.setSupplier(
                () -> sharedInstanceConfig.getValue(SharedInstanceConfig.INCLUDED_PREFIXES));
        EarlyOptions.SHARED_INSTANCES_EXCLUDED_PREFIXES.setSupplier(
                () -> sharedInstanceConfig.getValue(SharedInstanceConfig.EXCLUDED_PREFIXES));
        EarlyOptions.SHARED_INSTANCES_RESET_ON_EMPTY.setSupplier(
                () -> sharedInstanceConfig.getValue(SharedInstanceConfig.RESET_ON_EMPTY));

        EarlyOptions.PATHFINDING_MAX_PATH_LENGTH.setSupplier(
                () -> config.getValue(EarlyConfig.PATHFINDING_MAX_PATH_LENGTH));
        EarlyOptions.PATHFINDING_OPEN_NODES_LIMIT.setSupplier(
                () -> config.getValue(EarlyConfig.PATHFINDING_OPEN_NODES_LIMIT));
        EarlyOptions.PATHFINDING_TOTAL_NODES_LIMIT.setSupplier(
                () -> config.getValue(EarlyConfig.PATHFINDING_TOTAL_NODES_LIMIT));
        EarlyOptions.PATHFINDING_MAX_NEW_SEARCHES_PER_TICK.setSupplier(
                () -> config.getValue(EarlyConfig.PATHFINDING_MAX_NEW_SEARCHES_PER_TICK));
        EarlyOptions.PATHFINDING_MAX_NODE_EXPANSIONS_PER_TICK.setSupplier(
                () -> config.getValue(EarlyConfig.PATHFINDING_MAX_NODE_EXPANSIONS_PER_TICK));
        EarlyOptions.SHUTDOWN_SAVE_TIMEOUT_SECONDS.setSupplier(
                () -> config.getValue(EarlyConfig.SHUTDOWN_SAVE_TIMEOUT_SECONDS));
        EarlyOptions.BACKGROUND_SAVE_WAIT_SECONDS.setSupplier(
                () -> config.getValue(EarlyConfig.BACKGROUND_SAVE_WAIT_SECONDS));
        EarlyOptions.EXTERNAL_AUTH_FILE.setSupplier(() -> config.getValue(EarlyConfig.EXTERNAL_AUTH_FILE));

        EarlyOptions.setAvailable(true);
        if (EarlyOptions.isMixinEnabled("MixinAdaptiveTracker") && EarlyOptions.adaptiveBounds() == null) {
            if (EarlyOptions.isMixinEnabled("MixinPlayerChunkTrackerSystems")) {
                LOGGER.atWarning().log("Mixins.Tuning.ChunkStreaming takes precedence over"
                        + " Mixins.Tuning.AdaptiveChunkStreaming. Only fixed limits apply.");
            } else {
                LOGGER.atWarning().log(
                        "config.json: Invalid Early.Adaptive* limits. AdaptiveChunkStreaming is off."
                                + " Use positive integers, minimum <= initial <= maximum and at most 238609294 sections per tick.");
            }
        }
    }

    private void registerComponents() {
        tickThrottledComponent = getEntityStoreRegistry()
                .registerComponent(TickThrottled.class, "Refixes_TickThrottled", TickThrottled.CODEC);
    }

    private void registerFixes() {
        fixSummary.clear();
        RuntimeConfig runtime = RuntimeConfig.get();
        TuningConfig tuning = runtime.getValue(RuntimeConfig.TUNING_CONFIG);
        FeaturesConfig features = runtime.getValue(RuntimeConfig.FEATURES_CONFIG);
        RecoveryConfig recovery = runtime.getValue(RuntimeConfig.RECOVERY_CONFIG);
        DiagnosticsConfig diagnostics = runtime.getValue(RuntimeConfig.DIAGNOSTICS_CONFIG);
        CompatibilityConfig compatibility = runtime.getValue(RuntimeConfig.COMPATIBILITY_CONFIG);

        UnknownBlockCleanerConfig cleaner = recovery.getValue(RecoveryConfig.UNKNOWN_BLOCK_CLEANER_CONFIG);
        applyExactVersionFix(
                "Unknown block cleaner",
                cleaner.getValue(UnknownBlockCleanerConfig.ENABLED),
                "permanently removes unknown blocks, fluids and items",
                () -> UnknownBlockCleaner.registerEvents(this));

        // Systems
        CorrectnessConfig correctness = runtime.getValue(RuntimeConfig.CORRECTNESS_CONFIG);
        applyFix(
                "Crafting manager fix",
                correctness.getValue(CorrectnessConfig.CRAFTING_MANAGER),
                () -> getEntityStoreRegistry().registerSystem(new CraftingManagerFixSystem()));
        EntityDespawnTimerConfig despawn = tuning.getValue(TuningConfig.ENTITY_DESPAWN_TIMER_CONFIG);
        applyFix(
                "Entity despawn timer",
                despawn.shouldRegisterSystem(),
                () -> getEntityStoreRegistry().registerSystem(new EntityDespawnTimerSystem()));
        TickThrottledCleanupConfig cleanup = compatibility.getValue(CompatibilityConfig.TICK_THROTTLED_CLEANUP_CONFIG);
        applyExactVersionFix(
                "Tick-throttled NPC cleanup",
                cleanup.isEnabled(),
                "removes components from saved NPCs",
                () -> getEntityStoreRegistry().registerSystem(new AiTickThrottlerCleanupSystem()));
        if (cleanup.getValue(TickThrottledCleanupConfig.LEGACY_CLEANUP)) {
            LOGGER.atWarning().log("Runtime.Compatibility.TickThrottledCleanup.LegacyCleanup is on. It unfreezes every"
                    + " loading NPC that has a freeze without a Refixes marker, including NPCs frozen with /npc freeze"
                    + " or by another mod. Turn it off once a save from Refixes 0.2.0 has loaded and saved.");
        }

        // Services
        applyFixWithFallback(
                "Per-player hot radius",
                tuning.getValue(TuningConfig.PER_PLAYER_RADIUS_CONFIG).getValue(PerPlayerHotRadiusConfig.ENABLED),
                () -> perPlayerHotRadiusService = new PerPlayerHotRadiusService(),
                "MixinChunkTrackerRadiusWrites");
        applyFix(
                "Server watchdog",
                diagnostics.getValue(DiagnosticsConfig.WATCHDOG_CONFIG).shouldRegisterService(),
                () -> {
                    watchdogService = new WatchdogService();
                    watchdogService.registerEvents(this);
                });
        applyFixWithFallback(
                "Idle player handler",
                tuning.getValue(TuningConfig.IDLE_PLAYER_HANDLER_CONFIG).getValue(IdlePlayerHandlerConfig.ENABLED),
                () -> idlePlayerService = new IdlePlayerService(),
                "MixinChunkTrackerRadiusWrites",
                "MixinPlayerRadiusWrites");
        applyFix(
                "AI tick throttler",
                tuning.getValue(TuningConfig.AI_TICK_THROTTLER_CONFIG).getValue(AiTickThrottlerConfig.ENABLED),
                () -> {
                    aiTickThrottler = new AiTickThrottlerService();
                    getEntityStoreRegistry().registerSystem(new AiTickThrottlerClockSystem(aiTickThrottler));
                    getEntityStoreRegistry().registerSystem(new AiTickThrottlerForcePushSystem(aiTickThrottler));
                },
                "MixinThrottleFreezeSave",
                "MixinFrozenOwnership",
                "MixinMotionControllerAccess");
        applyFixWithFallback(
                "Idle world pause",
                tuning.getValue(TuningConfig.IDLE_WORLD_PAUSE_CONFIG).getValue(IdleWorldPauseConfig.ENABLED),
                () -> idleWorldPauseService = new IdleWorldPauseService(),
                "MixinWorldPauseOwner");
        boolean sharedInstanceStorage = compatibility.getValue(CompatibilityConfig.EXISTING_SHARED_INSTANCES);
        if (sharedInstanceStorage
                && Early.hasMixins("MixinChunkGridAccess", "MixinChunkStoreAccess")
                && (!ChunkGridAccess.class.isAssignableFrom(ChunkStore.class)
                        || !ChunkStoreAccess.class.isAssignableFrom(ChunkStore.class))) {
            throw new IllegalStateException("Shared early classes do not match. Update Hyinit and Refixes together.");
        }
        applyFix(
                "Shared instance storage",
                sharedInstanceStorage,
                () -> {
                    SharedInstanceStorage.registerEvents(this);
                    getChunkStoreRegistry().registerSystem(new SharedInstancePersistenceSystem());
                    getChunkStoreRegistry().registerSystem(new SharedInstanceChunkSaveSkipSystem());
                    new SharedInstanceBootUnloader().registerEvents(this);
                    EarlyOptions.SHARED_INSTANCES_STORAGE_AVAILABLE.setSupplier(() -> true);
                    if (EarlyOptions.isMixinEnabled("MixinInstancesPlugin")) {
                        new SharedInstanceStartupReport().registerEvents(this);
                    }
                },
                "MixinChunkGridAccess",
                "MixinChunkStoreAccess");
        if (sharedInstanceStorage && !Early.hasMixins("MixinChunkGridAccess", "MixinChunkStoreAccess")) {
            if (SharedInstanceConfig.get().getValue(SharedInstanceConfig.RESET_ON_EMPTY)) {
                LOGGER.atWarning().log("Mixins.Features.SharedInstanceStorage is not applied on this start and"
                        + " Runtime.Features.SharedInstances.ResetOnEmpty is on, so Hytale's own instance removal rules"
                        + " decide when instance-shared- worlds are removed and deleted, timeouts included.");
            } else {
                SharedInstanceStorage.registerDeletionGuard(this);
                getChunkStoreRegistry().registerSystem(new SharedInstancePersistenceSystem());
                LOGGER.atWarning().log("Mixins.Features.SharedInstanceStorage is not applied on this start, so Hytale"
                        + " would delete removed instance-shared- worlds. Runtime.Compatibility.ExistingSharedInstances"
                        + " is on, so Refixes keeps their folders, but shared instance storage is off until the switch"
                        + " applies again.");
            }
        }
        ChunkLoaderConfig chunkLoader = features.getValue(FeaturesConfig.CHUNK_LOADER_CONFIG);
        applyFix("Chunk loader", chunkLoader.getValue(ChunkLoaderConfig.ENABLED), () -> {
            chunkLoaderService = new ChunkLoaderService(dataDirectory);
            getCommandRegistry().registerCommand(new ChunkLoaderCommand(chunkLoaderService));
            getChunkStoreRegistry().registerSystem(new ChunkLoaderSectionSystem(chunkLoaderService));
            getChunkStoreRegistry().registerSystem(new ChunkLoaderSectionLifecycleSystem(chunkLoaderService));
            getChunkStoreRegistry().registerSystem(new ChunkLoaderSectionLifecycleSystem.Changes(chunkLoaderService));
            getChunkStoreRegistry().registerSystem(new ChunkLoaderSectionLifecycleSystem.Stores(chunkLoaderService));
            new ChunkLoaderWorldListener(chunkLoaderService).registerEvents(this);
            getEventRegistry().registerGlobal(EventPriority.LAST, RemoveWorldEvent.class, event -> {
                if (!event.isCancelled()) chunkLoaderService.unloadWorld(event.getWorld());
            });
        });
        getCommandRegistry().registerCommand(new PatchCountersCommand());
        logFixSummary();
    }

    private void logEarlyState() {
        LOGGER.atInfo().log("Early patches: %s", EarlyState.describe());
        if (!Early.isEnabled() || !EarlyOptions.hasMixinSelection()) {
            LOGGER.atWarning().log("Early patches are off because Refixes was not loaded as an early plugin."
                    + " Put the Refixes JAR in earlyplugins and start the server with Hyinit to apply them.");
            return;
        }
        List<String> mixins = EarlyOptions.enabledMixins();
        if (!mixins.isEmpty()) LOGGER.atInfo().log("Selected Mixin classes: %s", String.join(", ", mixins));
        List<String> changed = EarlyOptions.changedSwitches();
        if (!changed.isEmpty()) LOGGER.atInfo().log("Changed switches: %s", String.join(", ", changed));
        List<String> skipped = EarlyOptions.skippedSwitches();
        if (!skipped.isEmpty()) LOGGER.atWarning().log("Skipped switches: %s", String.join(", ", skipped));
        for (String note : EarlyOptions.startupNotes()) LOGGER.atWarning().log("%s", note);
    }

    private void logFixSummary() {
        LOGGER.atInfo().log("=== Refixes runtime patches ===");
        for (String summary : fixSummary) LOGGER.atInfo().log(summary);
    }

    public static void featureStopped(String name) {
        Refixes plugin = instance;
        if (plugin == null) return;
        int row = plugin.fixSummary.indexOf("  - [x] " + name);
        if (row < 0) return;
        plugin.fixSummary.set(row, "  - [ ] " + name + " (STOPPED)");
        plugin.logFixSummary();
    }

    private void applyExactVersionFix(String name, boolean apply, String effect, Runnable fix) {
        if (apply && !ExactVersion.applies()) {
            String running = HytaleVersions.running();
            LOGGER.atWarning().log(
                    "%s is off on this start. It %s, so it runs only on Hytale %s, the versions this Refixes build"
                            + " was made for. This server runs Hytale %s.%s",
                    name,
                    effect,
                    ExactVersion.targets(),
                    running == null ? "unknown" : running,
                    ExactVersion.overridable() ? " OtherServerVersions set to AllPatches turns it on." : "");
            apply = false;
        }
        applyFix(name, apply, fix);
    }

    private void applyFixWithFallback(String name, boolean apply, Runnable fix, String... mixins) {
        if (apply && !Early.hasMixins(mixins)) {
            LOGGER.atInfo().log("%s runs in value-check mode because its Hyinit patches are not loaded", name);
        }
        applyFix(name, apply, fix);
    }

    private void applyFix(String name, boolean apply, Runnable fix, String... mixins) {
        if (apply && !Early.hasMixins(mixins)) {
            LOGGER.atWarning().log("%s is inactive without its early mixins", name);
            apply = false;
        }
        if (apply) {
            try {
                fix.run();
                fixSummary.add("  - [x] " + name);
            } catch (Exception e) {
                LOGGER.atSevere().withCause(e).log("Failed to apply fix: " + name);
                fixSummary.add("  - [ ] " + name + " (FAILED)");
            }
        } else {
            fixSummary.add("  - [ ] " + name);
        }
    }

    public ComponentType<EntityStore, TickThrottled> getTickThrottledComponent() {
        return tickThrottledComponent;
    }

    public static Refixes get() {
        return instance;
    }
}
