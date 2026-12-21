package cc.irori.refixes.early;

import cc.irori.refixes.version.HytaleLine;
import cc.irori.refixes.version.HytaleVersions;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.launch.MixinInitialisationError;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public class RefixesMixinPlugin implements IMixinConfigPlugin {

    private static final Path CONFIG_PATH = Paths.get("mods", "IroriPowered_Refixes", "Refixes.json");
    private static final Path RUNTIME_CONFIG_PATH = CONFIG_PATH.resolveSibling("config.json");
    static final String OTHER_SERVER_VERSIONS = "OtherServerVersions";
    static final String NEVER = "Never";
    static final String SAME_MINOR_VERSION = "SameMinorVersion";
    static final String ALL_NEWER_VERSIONS = "AllNewerVersions";
    static final String ALL_PATCHES = "AllPatches";
    static final String OTHER_SERVER_VERSIONS_DEFAULT = SAME_MINOR_VERSION;
    static final List<String> OTHER_SERVER_VERSIONS_VALUES =
            List.of(NEVER, SAME_MINOR_VERSION, ALL_NEWER_VERSIONS, ALL_PATCHES);
    private static final Set<String> SAME_VERSION_CATEGORIES = Set.of("Recovery");
    private static final String SAME_VERSION_REASON = "Recovery switches change how Hytale handles failures, and Hytale"
            + " changes that handling between versions, so they apply only on the version Refixes was built for";

    private record WorldData(boolean destructive, String reason) {}

    private static final List<String> CATEGORIES = List.of(
            "Correctness",
            "Optimizations",
            "Tuning",
            "Features",
            "Recovery",
            "Compatibility",
            "Diagnostics",
            "Experimental");

    private static final List<String> TARGET_SERVER_VERSIONS =
            Arrays.stream(HytaleLine.values()).map(HytaleLine::target).toList();

    private static volatile String targetVersion = TARGET_SERVER_VERSIONS.getFirst();

    private record MixinToggle(
            String[] jsonPath,
            boolean defaultEnabled,
            List<String> mixins,
            boolean runtimeDependency,
            List<String> uses,
            WorldData worldData) {
        MixinToggle with(List<String> uses, WorldData worldData) {
            return new MixinToggle(jsonPath, defaultEnabled, mixins, runtimeDependency, uses, worldData);
        }
    }

    enum Gate {
        ALL,
        OVERRIDDEN,
        UNCHANGED,
        DISABLED
    }

    private record Dependency(String feature, String dependency) {}

    private static final String HYINIT_PLUGIN_ID = "IroriPowered:Refixes";

    private static final int REQUIRED_HYINIT_API = 3;

    private static final List<Dependency> DEPENDENCIES =
            List.of(new Dependency("Mixins.Features.SharedInstances", "Mixins.Features.SharedInstanceStorage"));

    private static final List<MixinToggle> TOGGLES = List.of(
            toggle("Optimizations", "SpawnManagerRecalc", false, "MixinWorldSpawnManager", "MixinWorldSpawnLifecycle"),
            toggle("Optimizations", "RepulsionTicker", false, "MixinRepulsionTicker"),
            toggle("Optimizations", "RepulsionNeighbors", false, "MixinRepulsionNeighbors"),
            toggle("Optimizations", "DefaultMovementResistance", false, "MixinDefaultMovementResistance"),
            toggle(
                    "Optimizations",
                    "FlockSensorGate",
                    false,
                    "MixinFlockSensorGate",
                    "MixinFlockSearch",
                    "MixinEntityFilterFlockAccess"),
            toggle(
                    "Optimizations",
                    "GeneratorAllocations",
                    false,
                    "MixinCountedPixelContainerSingleton",
                    "MixinBiomeDistanceStageLoops",
                    "MixinBiomeDistanceStageLoops$Counter",
                    "MixinBiomeDistanceStageLoops$Entries"),
            toggle("Optimizations", "GeneratorBufferCapacity", false, "MixinGeneratorBufferCapacity"),
            destructive(
                    toggle(
                            "Optimizations",
                            "SectionSerializationScratch",
                            false,
                            "MixinSectionSerializationScope",
                            "MixinBlockSectionTickScratch"),
                    "reuses temporary storage during section encoding"),
            destructive(
                    toggle("Optimizations", "CodecMetadata", true, "MixinCodecMetadata"),
                    "changes codec metadata handling while data is saved and loaded"),
            toggle(
                    "Optimizations",
                    "AssetPartSnapshotSharing",
                    false,
                    "MixinPacketHandlerAssetParts",
                    "MixinCachedPacketAccess"),
            toggle("Optimizations", "SectionPacketCacheRelease", false, "MixinSectionPacketCacheRelease"),
            toggle("Optimizations", "TickingBitsTrim", false, "MixinBlockSectionTickingBitsTrim"),
            toggle(
                    "Optimizations",
                    "EffectRefreshSync",
                    false,
                    "MixinEffectRefreshSync",
                    "MixinLivingEntityEffectResend"),
            toggle(
                    "Optimizations",
                    "EntityUpdateReuse",
                    false,
                    "MixinEntityViewerReuse",
                    "MixinEntityViewerReuse$EntityBinding",
                    "MixinEntityViewerReuse$ComponentBinding",
                    "MixinEntityUpdateReuse",
                    "MixinSendPacketsReuse"),
            toggle("Diagnostics", "HytaleServer", true, "MixinHytaleServer"),
            toggle("Diagnostics", "PatchCounters", false),
            toggle("Tuning", "ChunkStreaming", false, "MixinPlayerChunkTrackerSystems", "MixinPlayerViewRadius"),
            toggle(
                    "Tuning",
                    "AdaptiveChunkStreaming",
                    false,
                    "MixinAdaptiveTracker",
                    "MixinAdaptiveWorld",
                    "MixinAdaptivePing"),
            additive(
                    toggle("Tuning", "WorldMapLookahead", false, "MixinWorldMapLookahead"),
                    "limits how far the world map requests terrain"),
            additive(
                    toggle(
                            "Tuning",
                            "WorldMapExistingTerrain",
                            false,
                            "MixinImageBuilderExistingTerrain",
                            "MixinWorldMapTrackerMissingTerrainV08",
                            "MixinWorldMapImageTrackerMissingTerrain",
                            "MixinChunkGridExistingTerrainV08"),
                    "lets the map load or generate surface sections of existing chunk columns"),
            toggle(
                    "Tuning",
                    "CubicVerticalRadius",
                    false,
                    "MixinChunkTrackerVerticalRadius",
                    "MixinSphereSpiralIteratorVertical"),
            toggle("Tuning", "TickWait", true, "MixinTickSleep"),
            toggle("Tuning", "PathfindingLimits", false, "MixinAStarLimits"),
            using(
                    toggle("Tuning", "QuicInitialCongestionWindow", false, "MixinQuicheListenerCongestionWindow"),
                    "MixinQuicheNativeAccess"),
            additive(
                    toggle(
                            "Features",
                            "OriginRetention",
                            false,
                            "MixinChunkUnloadingSystem",
                            "MixinSectionUnloadingSystem"),
                    "only keeps the origin chunk loaded so it is never unloaded early"),
            destructive(
                    toggle(
                            "Features",
                            "SharedInstances",
                            false,
                            "MixinInstancesPlugin",
                            "MixinSharedInstanceResetWorldV08",
                            "MixinSharedInstanceResetRemovalV08",
                            "MixinSharedInstanceResetUniverseV08"),
                    "resets shared instance worlds by deleting their saved folders"),
            destructive(
                    toggle(
                            "Features",
                            "SharedInstanceStorage",
                            true,
                            "MixinChunkGridAccess",
                            "MixinChunkStoreAccess",
                            "MixinSharedInstanceWorld",
                            "MixinSharedInstanceStartup",
                            "MixinSharedInstanceRemoval"),
                    "replaces the chunk saver so each shared instance chunk is written once and later"
                            + " saves and removals are dropped"),
            toggle("Features", "WorldPauseCommand", false, "MixinWorldPauseCommand"),
            toggle("Recovery", "ShutdownSaveTimeout", false, "MixinStoreShutdown", "MixinWorldShutdown"),
            toggle("Recovery", "TickSurvival", false, "MixinStoreTickGuard", "MixinCommandBufferAccess"),
            toggle("Recovery", "CorruptSectionReset", false, "MixinBlockSectionSafety", "MixinBlockSectionQuarantine"),
            toggle("Recovery", "MotionControllerBase", false, "MixinMotionControllerBase"),
            toggle("Recovery", "TurnOffTeleportersSystem", false, "MixinTurnOffTeleportersSystem"),
            toggle(
                    "Recovery",
                    "UnresolvedNPCRoles",
                    false,
                    "MixinNPCSectionActivation",
                    "MixinNPCRoleActivationV08",
                    "MixinUnresolvedNPCRoleChangeV08",
                    "MixinRoleChangeRequestAccess",
                    "MixinRoleChangeFlagAccess",
                    "MixinBuilderDependencyAccess",
                    "MixinBuilderValidationReferences"),
            toggle("Recovery", "InvalidCollisionData", false, "MixinCollisionModule"),
            toggle("Correctness", "MountPlugin", true, "MixinMountPlugin"),
            toggle(
                    "Correctness",
                    "OutgoingQueueLimits",
                    true,
                    "MixinQuicheChannel",
                    "MixinQuicheConnection",
                    "MixinQuicheNativeAccess",
                    "MixinNettyChannelConnection",
                    "MixinCommonAssetBroadcast",
                    "MixinCommonAssetMonitorBroadcast",
                    "MixinQuicStreamProgress",
                    "MixinSetupAssetPacing",
                    "MixinSetupStagePacing",
                    "MixinSetupConfigPacing"),
            toggle(
                    "Correctness",
                    "QuicCloseRetention",
                    true,
                    "MixinQuicChannelClose",
                    "MixinQuicConnectionAccess",
                    "MixinQuicTimeoutAccess"),
            toggle(
                    "Correctness",
                    "ChunkSectionFences",
                    true,
                    "MixinChunkTrackerSectionFence",
                    "MixinChunkTrackerQueryReentry",
                    "MixinReplicateSnapshotFenceV08",
                    "MixinFluidReplicateLoadFenceV08",
                    "MixinFluidReplicateSnapshotFenceV08",
                    "MixinTrackedColumnSectionFence",
                    "MixinChunkTrackerNotificationResyncV08",
                    "MixinBlockChunkNotificationPacket",
                    "MixinEnvironmentNotificationPacket",
                    "MixinWorldNotificationHandlerV08",
                    "MixinPacketHandlerSectionFence"),
            toggle("Recovery", "InteractionChain", false, "MixinInteractionChain"),
            toggle("Correctness", "MarkerAddRemoveSystem", true, "MixinMarkerAddRemoveSystem"),
            toggle("Correctness", "AuthSessionRetry", true, "MixinServerAuthSessionRetry"),
            toggle("Correctness", "TickingSpawnMarkerSystem", true, "MixinTickingSpawnMarkerSystemV08"),
            toggle("Recovery", "WorldSpawningSystem", false, "MixinWorldSpawningSystem"),
            toggle("Recovery", "DuplicateComponentReferences", false, "MixinBlockComponentChunk"),
            toggle("Correctness", "TrackedPlacementOnAddRemove", true, "MixinTrackedPlacementOnAddRemove"),
            toggle("Compatibility", "DisableLiveConfig", false, "MixinLiveConfigModule"),
            toggle("Compatibility", "ServerAuthManager", true, "MixinServerAuthManager", "MixinOptions"),
            toggle("Compatibility", "UpdateCheckCommand", true, "MixinUpdateCheckCommand"),
            toggle("Compatibility", "UpdateDownloadCommand", true, "MixinUpdateDownloadCommand"),
            toggle("Compatibility", "UpdateModule", true, "MixinUpdateModule"),
            toggle("Compatibility", "WorldConfig", true, "MixinWorldConfig"),
            runtimeToggle("PlayerRadius", "MixinChunkTrackerRadiusWrites", "MixinPlayerRadiusWrites"),
            runtimeToggle("ServerViewRadius", "MixinServerViewRadius"),
            destructive(
                    runtimeToggle(
                            "AiTickThrottler",
                            "MixinThrottleFreezeSave",
                            "MixinFrozenOwnership",
                            "MixinMotionControllerAccess"),
                    "strips Frozen components from the NPC data it writes"),
            runtimeToggle("IdleWorldPause", "MixinWorldPauseOwner"),
            destructive(
                    runtimeToggle("UnknownBlockCleaner", "MixinBlockComponentSectionAccess", "MixinFluidSection"),
                    "serves the runtime cleaner that permanently removes unknown blocks, fluids and items"),
            toggle("Correctness", "WindowManager", true, "MixinWindowManager", "MixinWindowAccess"),
            toggle(
                    "Correctness",
                    "ConfigLoad",
                    true,
                    "MixinConfig",
                    "MixinPluginConfigWrites",
                    "MixinPluginManagerConfigWrites"),
            toggle("Correctness", "PluginPreload", true, "MixinPluginManagerPreload", "MixinPluginBaseShutdownAccess"),
            toggle("Correctness", "PluginLoaderCache", true, "MixinPluginManagerLoaderCache"),
            toggle(
                    "Correctness",
                    "PluginManifestErrors",
                    true,
                    "MixinPluginManagerManifestErrors",
                    "MixinAssetModuleManifestErrors"),
            toggle("Correctness", "PacketStringSize", true, "MixinPacketIOStringSize"),
            toggle(
                    "Correctness",
                    "SectionPacketViewers",
                    true,
                    "MixinWorldNotificationHandlerSectionViewers",
                    "MixinBlockAnimationSectionViewers",
                    "MixinMusicEmitterSectionViewers"),
            destructive(
                    toggle(
                            "Correctness",
                            "WorldTransfer",
                            true,
                            "MixinWorldTransfer",
                            "MixinPlayerTeleport",
                            "MixinEntityTransferAdmissionV08",
                            "MixinUniverseResetOwnership",
                            "MixinPlayerResetCommand"),
                    "moves players and entities between world saves"),
            destructive(
                    toggle(
                            "Correctness",
                            "StorageOrdering",
                            true,
                            "MixinSaveCompletionWorld",
                            "MixinSaveCompletionShutdown",
                            "MixinSaveCompletionTicking",
                            "MixinSaveCompletionChunk",
                            "MixinSaveCompletionSection",
                            "MixinSaveCompletionEntity",
                            "MixinSaveCompletionRocksDb",
                            "MixinIndexedColumnSaveOrder",
                            "MixinIndexedCacheLifetime",
                            "MixinIndexedLoaderLifetime",
                            "MixinIndexedProviderLifetime",
                            "MixinWorldTransferCleanup",
                            "MixinUniverseWorldReuse",
                            "MixinInstanceWorldReuse",
                            "MixinCreativeHubWorldReuse",
                            "MixinRocksDbColumnSaveOrder"),
                    "defers deleting removed world folders and can stop waiting for storage to close at shutdown"),
            additive(
                    toggle(
                            "Correctness",
                            "ChunkSaveQueueOrder",
                            true,
                            "MixinChunkSaveQueueOrder",
                            "MixinChunkSaveQueueData"),
                    "only puts requeued chunks at the back of the save queue"),
            additive(
                    toggle(
                            "Correctness",
                            "ChunkSaveConcurrency",
                            true,
                            "MixinChunkSaveConcurrency",
                            "MixinSavableSaveInterval",
                            "MixinFloodLightSaveInterval",
                            "MixinBlockTickSaveInterval",
                            "MixinSectionSaveInterval"),
                    "only increases save concurrency and spaces lighting, block tick and random tick writes"),
            additive(
                    toggle(
                            "Correctness",
                            "BlockChangeSaving",
                            true,
                            "MixinBlockSectionSaveMarks",
                            "MixinRandomTickSaveScope",
                            "MixinChunkGridSectionSaveOwnerV08",
                            "MixinFloodLightSaveOwnerV08"),
                    "only marks block sections dirty when their blocks change"),
            toggle("Correctness", "TransferCombatClock", true, "MixinTransferCombatClock", "MixinPlayerRefCombatClock"),
            toggle(
                    "Correctness",
                    "ParallelTaskLifecycle",
                    true,
                    "MixinParallelTask",
                    "MixinParallelRangeTask",
                    "MixinParallelRangeTask$SubTask",
                    "MixinParallelTaskData"),
            additive(
                    toggle(
                            "Correctness",
                            "ChunkStoreSectionBackoffDeadlock",
                            true,
                            "MixinChunkStoreSectionBackoffDeadlock",
                            "MixinChunkStoreLoadStateFail"),
                    "only avoids a lock deadlock when a chunk load fails"),
            toggle(
                    "Correctness",
                    "ReadOnlyChunkUnload",
                    true,
                    "MixinReadOnlyChunkUnload",
                    "MixinReadOnlySectionUnload",
                    "MixinReadOnlySectionStashV08",
                    "MixinReadOnlySectionStashCopyV08",
                    "MixinSectionStashSaveV08",
                    "MixinChunkSectionStashV08"),
            toggle("Correctness", "FluidSectionSerializeLock", true, "MixinFluidSectionSerializeLock"),
            toggle("Correctness", "DespawnSystem", true, "MixinDespawnSystem"),
            toggle("Correctness", "CommandBuffer", true, "MixinCommandBuffer"),
            toggle("Correctness", "EntityViewer", true, "MixinCombatTextVisibility"),
            toggle("Correctness", "EffectConditionClock", true, "MixinLivingEntityEffectSystem"),
            toggle("Correctness", "AssetInheritance", true, "MixinAssetStoreInheritance"),
            toggle("Correctness", "NPCKillsEntitySystem", true, "MixinNPCKillsEntitySystem"),
            toggle("Correctness", "PortalDeviceSummonPage", true, "MixinPortalDeviceSummonPage"),
            destructive(
                    toggle("Correctness", "RemovalSystem", true, "MixinRemovalSystem", "MixinPortalWorldAccessor"),
                    "starts the saved portal timer of shared instance worlds and changes when they are removed"),
            toggle("Correctness", "StateSupport", true, "MixinStateSupport"),
            toggle("Correctness", "DeployableOwnerComponent", true, "MixinDeployableOwnerComponent"),
            toggle("Correctness", "TeleportToPlayerCommand", true, "MixinTeleportToPlayerCommand"),
            toggle("Correctness", "StateAliasOrder", false, "MixinStateAliasOrder"),
            toggle("Correctness", "AnimationWaitSpeed", false, "MixinAnimationWaitSpeed"),
            toggle("Correctness", "MissingResponseCurve", true, "MixinMissingResponseCurve"),
            toggle(
                    "Correctness",
                    "TargetMissingSection",
                    true,
                    "MixinTargetMissingSection",
                    "MixinTargetMissingSectionLocation"),
            toggle("Correctness", "ChangeStatTarget", false, "MixinChangeStatTarget"),
            toggle("Correctness", "FluidDrain", false, "MixinFluidDrain"),
            toggle(
                    "Correctness",
                    "TriggerEffectAnyY",
                    false,
                    "MixinTriggerEffectCellKeysDoors",
                    "MixinTriggerEffectCellKeysReplace"),
            toggle("Correctness", "SkinGradientTone", true, "MixinSkinGradientTone"),
            toggle("Correctness", "BrushFluidPlacement", false, "MixinBrushFluidPlacement"),
            toggle("Correctness", "ItemPhysicsValues", false, "MixinItemPhysicsValues"),
            toggle("Correctness", "NPCMountRider", false, "MixinNPCMountRider"),
            toggle("Correctness", "GatewayReturnPoint", false, "MixinGatewayReturnPoint"),
            toggle("Correctness", "TeleportNetworkId", false, "MixinTeleportNetworkId"),
            using(
                    toggle("Correctness", "TickingThreadStart", true, "MixinTickingThreadStart"),
                    "MixinTickingThreadRunAccess"),
            additive(
                    using(
                            toggle(
                                    "Correctness",
                                    "WorldOwnership",
                                    true,
                                    "MixinUniverseWorldOwnershipV08",
                                    "MixinWorldOwnershipV08",
                                    "MixinPortalInvalidDestinationSystem"),
                            "MixinTickingThreadAccess"),
                    "only makes each world register and stop once by its owner"),
            toggle(
                    "Experimental",
                    "PathfindingBudget",
                    false,
                    "MixinBodyMotionFindBase",
                    "MixinWorldPathfindingBudget"));

    private static final MixinToggle BUFFER_CAPACITY = toggle("Mixins.Optimizations.GeneratorBufferCapacity");
    private static final MixinToggle SECTION_SCRATCH = toggle("Mixins.Optimizations.SectionSerializationScratch");

    private static volatile List<MixinToggle> activeToggles = TOGGLES;

    private static final Set<String> ALL_MIXINS = allMixins();

    private static final Set<String> SWITCH_PATHS = switchPaths();

    private String mixinPackage;
    private volatile Set<String> enabledMixins = Collections.emptySet();
    private volatile boolean initialized;

    private static MixinToggle toggle(String category, String key, boolean defaultEnabled, String... mixins) {
        return new MixinToggle(
                new String[] {"Mixins", category, key}, defaultEnabled, List.of(mixins), false, List.of(), null);
    }

    private static MixinToggle toggle(
            String category, String group, String key, boolean defaultEnabled, String... mixins) {
        return new MixinToggle(
                new String[] {"Mixins", category, group, key}, defaultEnabled, List.of(mixins), false, List.of(), null);
    }

    private static MixinToggle runtimeToggle(String key, String... mixins) {
        return new MixinToggle(
                new String[] {"Mixins", "Compatibility", key}, true, List.of(mixins), true, List.of(), null);
    }

    private static MixinToggle using(MixinToggle toggle, String... accessors) {
        return toggle.with(List.of(accessors), toggle.worldData);
    }

    private static MixinToggle additive(MixinToggle toggle, String reason) {
        return toggle.with(toggle.uses, new WorldData(false, reason));
    }

    private static MixinToggle destructive(MixinToggle toggle, String reason) {
        return toggle.with(toggle.uses, new WorldData(true, reason));
    }

    private static Set<String> allMixins() {
        Set<String> mixins = new HashSet<>();
        for (MixinToggle toggle : TOGGLES) {
            mixins.addAll(toggle.mixins);
            mixins.addAll(toggle.uses);
        }
        return Set.copyOf(mixins);
    }

    private static Set<String> switchPaths() {
        Set<String> paths = new HashSet<>();
        for (MixinToggle toggle : TOGGLES) paths.add(path(toggle));
        return Set.copyOf(paths);
    }

    private static String path(MixinToggle toggle) {
        return String.join(".", toggle.jsonPath);
    }

    @Override
    public void onLoad(String mixinPackage) {
        initialized = false;
        enabledMixins = Collections.emptySet();
        EarlyOptions.clearMixinSelection();
        this.mixinPackage = mixinPackage;
        try {
            load();
        } catch (IllegalStateException failure) {
            throw new MixinInitialisationError("[Refixes] " + failure.getMessage(), failure);
        }
    }

    private void load() {
        String text = readText(CONFIG_PATH);
        JsonObject config = parseConfig(CONFIG_PATH, text);
        JsonObject read = config.deepCopy();
        String duplicates = ConfigCheck.duplicates(text);
        if (duplicates != null) warn(CONFIG_PATH.getFileName() + ": " + duplicates);
        List<ConfigCheck.Change> edits = new ArrayList<>();
        for (String note : ConfigCheck.check(config, SWITCH_PATHS, edits))
            warn(CONFIG_PATH.getFileName() + ": " + note);
        boolean checked = !read.equals(config);
        String serverVersion = HytaleVersions.running();
        String versionLabel = serverVersion == null ? "unknown" : serverVersion;
        int hyinitApi;
        try {
            hyinitApi = HytaleVersions.hyinitApi();
        } catch (IllegalStateException failure) {
            disable(
                    config,
                    edits,
                    "hyinit-error:" + versionLabel,
                    "Early patches are off because " + failure.getMessage() + ". Report this with the stack trace"
                            + " that follows, and remove other JARs that bundle Hyinit or Mixin classes from"
                            + " earlyplugins.");
            failure.printStackTrace(System.out);
            return;
        }
        if (hyinitApi < REQUIRED_HYINIT_API) {
            String hyinit = HytaleVersions.hyinitVersion();
            disable(
                    config,
                    edits,
                    "hyinit:" + (hyinit == null ? "unknown" : hyinit),
                    "Early patches are off because " + (hyinit == null ? "this Hyinit" : "Hyinit " + hyinit)
                            + " is older than " + EarlyOptions.REQUIRED_HYINIT + ". Update Hyinit to "
                            + EarlyOptions.REQUIRED_HYINIT + " or newer.");
            return;
        }
        Set<String> unavailable = unavailable();
        activeToggles = activeToggles(unavailable);
        HytaleLine hytaleLine = HytaleLine.nearest(serverVersion);
        targetVersion = hytaleLine.target();
        HytaleLine.Relation relation = hytaleLine.gate(serverVersion);
        Gate gate = gate(serverVersion, otherServerVersions(config));
        boolean overridden = gate == Gate.OVERRIDDEN;
        boolean unchangedOnly = gate == Gate.UNCHANGED;
        if (gate == Gate.DISABLED) {
            disable(
                    config,
                    edits,
                    "disabled:" + versionLabel,
                    refusal(relation, versionLabel),
                    unsupported(versionLabel, relation));
            return;
        }
        requireFabricMixinSupport(RefixesMixinPlugin.class.getClassLoader());
        JsonObject runtimeConfig = readConfig(RUNTIME_CONFIG_PATH);
        try {
            EarlyOptions.initializeOutgoingQueueLimits(runtimeConfig);
            EarlyOptions.setQuicInitialCongestionWindowPackets(QuicInitialCongestionWindow.fromConfig(runtimeConfig));
        } catch (IllegalStateException failure) {
            throw new IllegalStateException(RUNTIME_CONFIG_PATH + ": " + failure.getMessage(), failure);
        }
        String queueNote = OutgoingQueueLimits.minimumNote(runtimeConfig);
        if (queueNote != null) warn(queueNote);
        Set<String> required = runtimeDependencies(runtimeConfig);
        Map<String, String> unmet = new LinkedHashMap<>();
        JsonObject effective = withoutUnmetDependencies(config, unmet);
        if (toggleEnabled(effective, SECTION_SCRATCH)
                && (overridden
                        || !Collections.disjoint(unavailable, SECTION_SCRATCH.mixins)
                        || !EnvironmentScratchSites.compatible())) {
            setBoolean(effective, SECTION_SCRATCH.jsonPath, false);
            String requirement = "both section serializers on Hytale " + targetVersion;
            unmet.put(path(SECTION_SCRATCH), requirement);
            warn(path(SECTION_SCRATCH) + " is off on this start because it needs " + requirement + ".");
        }
        if (!unchangedOnly
                && toggleEnabled(effective, BUFFER_CAPACITY)
                && (!Collections.disjoint(unavailable, BUFFER_CAPACITY.mixins) || !GeneratorCapacityApi.compatible())) {
            setBoolean(effective, BUFFER_CAPACITY.jsonPath, false);
            String requirement = "a compatible generator capacity API";
            unmet.put(path(BUFFER_CAPACITY), requirement);
            warn(path(BUFFER_CAPACITY) + " is off on this start because it needs " + requirement + ".");
        }
        Set<String> selected = selection(effective, required, Set.of(), unavailable);
        Map<String, List<String>> skipped = Map.of();
        boolean sameMinor = relation == HytaleLine.Relation.NEWER_SAME_MINOR;
        if (unchangedOnly) {
            Map<String, List<String>> changes;
            try {
                changes = hyinitChanges(mixinPackage + ".", selected);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                warn("Could not compare the Hytale " + versionLabel + " code with the code Refixes was built for ("
                        + failure + ").");
                failure.printStackTrace(System.out);
                disable(config, edits, "disabled:" + versionLabel, unsupported(versionLabel, relation));
                return;
            }
            skipped = skippedSwitches(effective, required, changes, sameMinor);
            int switches = 0;
            for (MixinToggle toggle : activeToggles) {
                if (toggleEnabled(effective, toggle)
                        && !toggleMixins(toggle, required).isEmpty()) switches++;
            }
            selected = selection(effective, required, skipped.keySet(), unavailable);
            printUnchanged(versionLabel, switches, skipped);
        }
        enabledMixins = selected;
        long initialCwnd = EarlyOptions.quicInitialCongestionWindowPackets();
        if (initialCwnd > 0L && !selected.contains("MixinQuicheListenerCongestionWindow"))
            warn(QuicInitialCongestionWindow.KEY + "=" + initialCwnd + " does nothing on this start because"
                    + " Mixins.Tuning.QuicInitialCongestionWindow is not applied.");
        EarlyOptions.setMixinSelection(selected);
        EarlyOptions.setPatchCounters(toggleEnabled(config, "Diagnostics", "PatchCounters"));
        EarlyOptions.setVersionGate(
                (unchangedOnly ? "unchanged:" : overridden ? "overridden:" : "passed:") + versionLabel);
        EarlyOptions.setChangedSwitches(changedSwitches(config, unmet));
        List<String> skippedSwitches = new ArrayList<>(unmet.keySet());
        skippedSwitches.addAll(skipped.keySet());
        EarlyOptions.setSkippedSwitches(skippedSwitches);
        initialized = true;
        if (overridden) {
            warn("Version gate overridden for Hytale " + versionLabel + " by " + OTHER_SERVER_VERSIONS + "="
                    + ALL_PATCHES + ". Applying configured mixins.");
        }
        for (MixinToggle toggle : TOGGLES) {
            if (!toggle.defaultEnabled
                    && !activeToggles.contains(toggle)
                    && Boolean.TRUE.equals(getOptionalBoolean(config, toggle.jsonPath)))
                warn(path(toggle) + " is on, but its patch does not exist for Hytale " + versionLabel
                        + ", so it does nothing on this start.");
        }
        int defaults = withoutListedDefaults(config);
        if (defaults > 0) edits.add(ConfigCheck.defaults(defaults));
        report(edits, (checked || defaults > 0) && writeConfig(CONFIG_PATH, config));
        System.out.println("[Refixes] === Early mixin patches ===");
        for (String mixin : without(ALL_MIXINS, unavailable).stream().sorted().toList())
            System.out.println("[Refixes]   - " + (selected.contains(mixin) ? "[x] " : "[ ] ") + mixin);
        if (EarlyOptions.patchCountersEnabled())
            System.out.println("[Refixes] Patch counters are on. Run /patchcounters to read them.");
    }

    private void disable(JsonObject config, List<ConfigCheck.Change> changes, String gateState, String... lines) {
        report(changes, false);
        EarlyOptions.setMixinSelection(Set.of());
        EarlyOptions.setVersionGate(gateState);
        EarlyOptions.setChangedSwitches(changedSwitches(config, Map.of()));
        initialized = true;
        for (String line : lines) warn(line);
    }

    private static void report(List<ConfigCheck.Change> changes, boolean written) {
        for (ConfigCheck.Change change : changes) warn(CONFIG_PATH.getFileName() + ": " + change.line(written));
    }

    private static void warn(String line) {
        System.out.println("[Refixes] " + line);
        EarlyOptions.addStartupNote(line);
    }

    private static String unsupported(String versionLabel, HytaleLine.Relation relation) {
        return "Early mixins disabled for Hytale " + versionLabel + ". Refixes supports Hytale "
                + String.join(" and ", TARGET_SERVER_VERSIONS) + ". "
                + (relation == HytaleLine.Relation.OLDER
                        ? "Update Hytale to a supported version."
                        : "Update Refixes for this server version.");
    }

    private static String refusal(HytaleLine.Relation relation, String versionLabel) {
        String madeFor = ", the version this Refixes build was made for.";
        return switch (relation) {
            case OLDER ->
                "Hytale " + versionLabel + " is older than " + targetVersion + madeFor
                        + " Early patches apply on older versions only when " + OTHER_SERVER_VERSIONS + " is "
                        + ALL_PATCHES + ".";
            case NEWER_SAME_MINOR ->
                "Hytale " + versionLabel + " is newer than " + targetVersion + madeFor + " " + OTHER_SERVER_VERSIONS
                        + " is " + NEVER + ".";
            case NEWER_MINOR ->
                "Hytale " + versionLabel + " is newer than " + targetVersion + madeFor
                        + " On versions after Hytale " + HytaleLine.minor(targetVersion)
                        + " early patches apply only when " + OTHER_SERVER_VERSIONS + " is " + ALL_NEWER_VERSIONS
                        + " or " + ALL_PATCHES + ".";
            default -> "Refixes cannot compare the Hytale version " + versionLabel + " with " + targetVersion + madeFor;
        };
    }

    @SuppressWarnings("unchecked")
    static Map<String, List<String>> hyinitChanges(String prefix, Set<String> mixins)
            throws ReflectiveOperationException {
        Class<?> api = Class.forName(
                "cc.irori.hyinit.shared.HyinitDiagnostics", false, RefixesMixinPlugin.class.getClassLoader());
        Object baseline = api.getMethod("comparedBaseline", String.class).invoke(null, HYINIT_PLUGIN_ID);
        if (!(baseline instanceof String compared))
            throw new IllegalStateException("Hyinit did not compare the fingerprints of every Refixes JAR");
        if (HytaleLine.relation(targetVersion, compared) != HytaleLine.Relation.TARGET)
            throw new IllegalStateException("Hyinit compared the Refixes fingerprints with Hytale " + compared
                    + ", not with Hytale " + targetVersion);
        Map<String, List<String>> changes = new LinkedHashMap<>();
        ((Map<String, List<Map<String, String>>>)
                        api.getMethod("changedMixins", String.class).invoke(null, HYINIT_PLUGIN_ID))
                .forEach((mixin, entries) -> {
                    if (!mixin.startsWith(prefix)) return;
                    String name = mixin.substring(prefix.length());
                    if (!mixins.contains(name)) return;
                    List<String> reasons = new ArrayList<>();
                    for (Map<String, String> entry : entries) {
                        String member = entry.get("member");
                        String since = entry.get("baseline");
                        reasons.add(entry.get("kind") + " " + entry.get("class") + (member == null ? "" : "." + member)
                                + " " + entry.get("status") + (since == null ? "" : " since Hytale " + since));
                    }
                    changes.put(name, List.copyOf(reasons));
                });
        return changes;
    }

    static Gate gate(String serverVersion, String otherServerVersions) {
        HytaleLine hytaleLine = HytaleLine.nearest(serverVersion);
        HytaleLine.Relation relation = hytaleLine.gate(serverVersion);
        if (relation == HytaleLine.Relation.TARGET) return Gate.ALL;
        if (otherServerVersions.equals(ALL_PATCHES) && hytaleLine.covers(serverVersion)) return Gate.OVERRIDDEN;
        boolean unchanged = switch (relation) {
            case NEWER_SAME_MINOR -> !otherServerVersions.equals(NEVER);
            case NEWER_MINOR -> otherServerVersions.equals(ALL_NEWER_VERSIONS);
            default -> false;
        };
        return unchanged ? Gate.UNCHANGED : Gate.DISABLED;
    }

    private static String otherServerVersions(JsonObject config) {
        JsonElement value = config.get(OTHER_SERVER_VERSIONS);
        return value != null
                        && value.isJsonPrimitive()
                        && value.getAsJsonPrimitive().isString()
                        && OTHER_SERVER_VERSIONS_VALUES.contains(value.getAsString())
                ? value.getAsString()
                : OTHER_SERVER_VERSIONS_DEFAULT;
    }

    private Set<String> unavailable() {
        Set<String> unavailable = new HashSet<>();
        for (String mixin : ALL_MIXINS) {
            if (!HytaleVersions.mixinApplied(mixinPackage + "." + mixin)) unavailable.add(mixin);
        }
        return Set.copyOf(unavailable);
    }

    private static List<MixinToggle> activeToggles(Set<String> unavailable) {
        List<MixinToggle> active = new ArrayList<>();
        for (MixinToggle toggle : TOGGLES) {
            if (toggle.mixins.isEmpty() || !unavailable.containsAll(toggle.mixins)) active.add(toggle);
        }
        return List.copyOf(active);
    }

    private static Set<String> without(Set<String> mixins, Set<String> unavailable) {
        Set<String> kept = new HashSet<>(mixins);
        kept.removeAll(unavailable);
        return Set.copyOf(kept);
    }

    private static Set<String> toggleMixins(MixinToggle toggle, Set<String> required) {
        Set<String> mixins = new LinkedHashSet<>();
        for (String mixin : toggle.mixins) {
            if (!toggle.runtimeDependency || required.contains(mixin)) mixins.add(mixin);
        }
        mixins.addAll(toggle.uses);
        return mixins;
    }

    private static Set<String> selection(
            JsonObject config, Set<String> required, Set<String> skipped, Set<String> unavailable) {
        Set<String> enabled = new HashSet<>();
        for (MixinToggle toggle : activeToggles) {
            if (toggleEnabled(config, toggle) && !skipped.contains(path(toggle)))
                enabled.addAll(toggleMixins(toggle, required));
        }
        enabled.removeAll(unavailable);
        if (!enabled.contains("MixinSavableSaveInterval")) enabled.remove("MixinRandomTickSaveScope");
        return Set.copyOf(enabled);
    }

    private static Map<String, List<String>> skippedSwitches(
            JsonObject config, Set<String> required, Map<String, List<String>> changes, boolean sameMinor) {
        Map<String, List<String>> skipped = new LinkedHashMap<>();
        for (MixinToggle toggle : activeToggles) {
            if (!toggleEnabled(config, toggle)) continue;
            Set<String> mixins = toggleMixins(toggle, required);
            if (mixins.isEmpty()) continue;
            if (SAME_VERSION_CATEGORIES.contains(toggle.jsonPath[1])) {
                skipped.put(path(toggle), List.of(SAME_VERSION_REASON));
                continue;
            }
            if (toggle.jsonPath[2].equals("FlockSensorGate")) {
                skipped.put(path(toggle), List.of("flock search filtering depends on Hytale " + targetVersion));
                continue;
            }
            if (toggle == BUFFER_CAPACITY) {
                skipped.put(path(toggle), List.of("generator buffer sizing depends on Hytale " + targetVersion));
                continue;
            }
            WorldData worldData = toggle.worldData;
            if (worldData != null && worldData.destructive()) {
                skipped.put(
                        path(toggle),
                        List.of("it " + worldData.reason() + ", and switches that delete, move or rewrite world data"
                                + " apply only on Hytale " + targetVersion));
                continue;
            }
            if (worldData != null && !sameMinor) {
                skipped.put(
                        path(toggle),
                        List.of("it " + worldData.reason() + ", and switches that write, load or order world data"
                                + " apply only on Hytale " + HytaleLine.minor(targetVersion) + " versions"));
                continue;
            }
            List<String> reasons = new ArrayList<>();
            for (String mixin : mixins.stream().sorted().toList()) {
                for (String change : changes.getOrDefault(mixin, List.of())) reasons.add(mixin + ": " + change);
            }
            if (!reasons.isEmpty()) skipped.put(path(toggle), reasons);
        }
        for (boolean cascaded = true; cascaded; ) {
            cascaded = false;
            for (Dependency dependency : DEPENDENCIES) {
                if (skipped.containsKey(dependency.dependency())
                        && !skipped.containsKey(dependency.feature())
                        && toggleEnabled(config, toggle(dependency.feature()))) {
                    skipped.put(
                            dependency.feature(), List.of("needs " + dependency.dependency() + ", which is skipped"));
                    cascaded = true;
                }
            }
        }
        return skipped;
    }

    private static void printUnchanged(String versionLabel, int switches, Map<String, List<String>> skipped) {
        warn("Hytale " + versionLabel + " is newer than " + targetVersion
                + ", the version this Refixes build was made for. Applied " + (switches - skipped.size())
                + " patches whose Hytale code is unchanged, skipped " + skipped.size() + ".");
        for (Map.Entry<String, List<String>> entry : skipped.entrySet()) {
            warn("  - " + entry.getKey());
            for (String reason : entry.getValue()) warn("      " + reason);
        }
    }

    private static Set<String> runtimeDependencies(JsonObject runtimeConfig) {
        Set<String> required = new HashSet<>();
        boolean cleaner = getBoolean(runtimeConfig, "Runtime", "Recovery", "UnknownBlockCleaner", "Enabled");
        if (cleaner && getBoolean(runtimeConfig, "Runtime", "Recovery", "UnknownBlockCleaner", "ScanContainers"))
            required.add("MixinBlockComponentSectionAccess");
        if (cleaner && getBoolean(runtimeConfig, "Runtime", "Recovery", "UnknownBlockCleaner", "ScanFluids"))
            required.add("MixinFluidSection");
        if (getBoolean(runtimeConfig, "Runtime", "Tuning", "AiTickThrottler", "Enabled")) {
            required.add("MixinThrottleFreezeSave");
            required.add("MixinFrozenOwnership");
            required.add("MixinMotionControllerAccess");
        }
        if (getBoolean(runtimeConfig, "Runtime", "Tuning", "IdleWorldPause", "Enabled"))
            required.add("MixinWorldPauseOwner");
        if (getBoolean(runtimeConfig, "Runtime", "Tuning", "PerPlayerHotRadius", "MemoryGuardEnabled"))
            required.add("MixinServerViewRadius");
        boolean idlePlayer = getBoolean(runtimeConfig, "Runtime", "Tuning", "IdlePlayerHandler", "Enabled");
        if (idlePlayer
                || !Boolean.FALSE.equals(
                        getOptionalBoolean(runtimeConfig, "Runtime", "Tuning", "PerPlayerHotRadius", "Enabled")))
            required.add("MixinChunkTrackerRadiusWrites");
        if (idlePlayer) required.add("MixinPlayerRadiusWrites");
        return required;
    }

    private static JsonObject withoutUnmetDependencies(JsonObject config, Map<String, String> unmet) {
        JsonObject effective = config.deepCopy();
        for (boolean cascaded = true; cascaded; ) {
            cascaded = false;
            for (Dependency dependency : DEPENDENCIES) {
                MixinToggle feature = toggle(dependency.feature());
                if (!activeToggles.contains(feature)
                        || !toggleEnabled(effective, feature)
                        || toggleEnabled(effective, toggle(dependency.dependency()))) continue;
                setBoolean(effective, feature.jsonPath, false);
                unmet.put(dependency.feature(), dependency.dependency());
                warn(dependency.feature() + " is off on this start because it needs " + dependency.dependency()
                        + ", which is off. Turn on " + dependency.dependency() + " in " + CONFIG_PATH + " to use it.");
                cascaded = true;
            }
        }
        return effective;
    }

    private static MixinToggle toggle(String path) {
        for (MixinToggle toggle : TOGGLES) {
            if (path(toggle).equals(path)) return toggle;
        }
        throw new IllegalArgumentException("Unknown mixin policy: " + path);
    }

    private static boolean toggleEnabled(JsonObject config, String category, String key) {
        for (MixinToggle toggle : TOGGLES) {
            String[] path = toggle.jsonPath;
            if (path.length == 3 && path[1].equals(category) && path[2].equals(key))
                return toggleEnabled(config, toggle);
        }
        throw new IllegalArgumentException("Unknown mixin policy: " + category + "." + key);
    }

    private static boolean toggleEnabled(JsonObject config, MixinToggle toggle) {
        Boolean value = getOptionalBoolean(config, toggle.jsonPath);
        return value == null ? toggle.defaultEnabled : value;
    }

    private static List<String> changedSwitches(JsonObject config, Map<String, String> unmet) {
        List<String> changed = new ArrayList<>();
        if (!otherServerVersions(config).equals(OTHER_SERVER_VERSIONS_DEFAULT))
            changed.add(OTHER_SERVER_VERSIONS + "=" + otherServerVersions(config));
        for (MixinToggle toggle : activeToggles) {
            String dependency = unmet.get(path(toggle));
            boolean enabled = toggleEnabled(config, toggle);
            if (dependency != null) changed.add(path(toggle) + "=false (needs " + dependency + ", which is off)");
            else if (enabled != toggle.defaultEnabled) changed.add(path(toggle) + "=" + enabled);
        }
        return changed;
    }

    private static void requireFabricMixinSupport(ClassLoader loader) {
        int compatibility;
        try {
            Class<?> fabricUtil = Class.forName("org.spongepowered.asm.mixin.FabricUtil", false, loader);
            compatibility = fabricUtil.getField("COMPATIBILITY_LATEST").getInt(null);
        } catch (ReflectiveOperationException | LinkageError | SecurityException | IllegalArgumentException failure) {
            throw new IllegalStateException(
                    "Refixes requires Fabric Mixin 0.17.5 or newer. Update Hyinit and remove conflicting Mixin JARs.",
                    failure);
        }
        if (compatibility < 17005)
            throw new IllegalStateException("Refixes requires Fabric Mixin 0.17.5 or newer (detected compatibility "
                    + compatibility + "). Update Hyinit and remove older conflicting Mixin runtime JARs.");
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!initialized) return false;
        String simpleName = mixinClassName;
        if (mixinPackage != null && mixinClassName.startsWith(mixinPackage + "."))
            simpleName = mixinClassName.substring(mixinPackage.length() + 1);
        return enabledMixins.contains(simpleName);
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.equals(mixinPackage + ".MixinSectionSerializationScope")
                && targetClassName.equals(
                        "com.hypixel.hytale.server.core.universe.world.chunk.section.EnvironmentSection"))
            EnvironmentScratchSites.apply(targetClass);
    }

    private static JsonObject readConfig(Path path) {
        return parseConfig(path, readText(path));
    }

    private static String readText(Path path) {
        if (!Files.isRegularFile(path)) return "{}";
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException(
                    "Malformed Refixes config at " + path + ": " + failure.getMessage(), failure);
        }
    }

    private static JsonObject parseConfig(Path path, String text) {
        JsonElement element;
        try {
            element = JsonParser.parseString(text);
        } catch (Exception failure) {
            throw new IllegalStateException(
                    "Malformed Refixes config at " + path + ": " + failure.getMessage(), failure);
        }
        if (!element.isJsonObject())
            throw new IllegalStateException("Malformed Refixes config at " + path + ": root must be a JSON object");
        return element.getAsJsonObject();
    }

    private static int withoutListedDefaults(JsonObject config) {
        if (!config.has(OTHER_SERVER_VERSIONS) || !(config.get("Mixins") instanceof JsonObject mixins)) return 0;
        for (String category : CATEGORIES) {
            if (!(mixins.get(category) instanceof JsonObject)) return 0;
        }
        int removed = 0;
        if (OTHER_SERVER_VERSIONS_DEFAULT.equals(otherServerVersions(config))) {
            config.remove(OTHER_SERVER_VERSIONS);
            removed++;
        }
        for (MixinToggle toggle : TOGGLES) {
            Boolean value = getOptionalBoolean(config, toggle.jsonPath);
            if (value != null && value == toggle.defaultEnabled) {
                removeLeaf(config, toggle.jsonPath);
                removed++;
            }
        }
        return removed;
    }

    private static void removeLeaf(JsonObject root, String[] path) {
        JsonObject[] parents = new JsonObject[path.length];
        JsonObject current = root;
        for (int i = 0; i < path.length - 1; i++) {
            parents[i] = current;
            current = current.getAsJsonObject(path[i]);
        }
        current.remove(path[path.length - 1]);
        for (int i = path.length - 2; i >= 0 && current.isEmpty(); i--) {
            parents[i].remove(path[i]);
            current = parents[i];
        }
    }

    private static boolean writeConfig(Path path, JsonObject config) {
        String content = new GsonBuilder().setPrettyPrinting().create().toJson(config);
        try {
            Path target = Files.exists(path) ? path.toRealPath() : path.toAbsolutePath();
            Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(
                    target.getParent(), target.getFileName().toString(), ".tmp");
            try {
                if (Files.isRegularFile(target)) {
                    Files.copy(
                            target,
                            target.resolveSibling(target.getFileName() + ".bak"),
                            StandardCopyOption.REPLACE_EXISTING);
                    PosixFileAttributeView source = Files.getFileAttributeView(target, PosixFileAttributeView.class);
                    PosixFileAttributeView copy = Files.getFileAttributeView(temporary, PosixFileAttributeView.class);
                    if (source != null && copy != null)
                        copy.setPermissions(source.readAttributes().permissions());
                }
                Files.writeString(temporary, content, StandardCharsets.UTF_8);
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return true;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException | RuntimeException failure) {
            warn("WARNING: could not update " + path + " (" + failure
                    + "). The selected patches are applied; the file keeps its previous content.");
            failure.printStackTrace(System.out);
            return false;
        }
    }

    private static boolean getBoolean(JsonObject root, String... path) {
        return Boolean.TRUE.equals(getOptionalBoolean(root, path));
    }

    private static Boolean getOptionalBoolean(JsonObject root, String... path) {
        JsonElement current = root;
        for (String part : path) {
            if (current == null || !current.isJsonObject()) return null;
            current = current.getAsJsonObject().get(part);
        }
        return current != null
                        && current.isJsonPrimitive()
                        && current.getAsJsonPrimitive().isBoolean()
                ? current.getAsBoolean()
                : null;
    }

    private static void setBoolean(JsonObject root, String[] path, boolean value) {
        JsonObject current = root;
        for (int i = 0; i < path.length - 1; i++) {
            JsonElement child = current.get(path[i]);
            if (child == null || !child.isJsonObject()) {
                JsonObject created = new JsonObject();
                current.add(path[i], created);
                current = created;
            } else current = child.getAsJsonObject();
        }
        current.addProperty(path[path.length - 1], value);
    }
}
