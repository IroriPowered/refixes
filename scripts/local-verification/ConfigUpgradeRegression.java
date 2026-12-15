package cc.irori.refixes.config.impl;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.component.TickThrottled;
import cc.irori.refixes.config.UnknownConfigKeys;
import cc.irori.refixes.listener.CrashRecoveryNotice;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.config.CrashRecoveryConfig;
import com.hypixel.hytale.server.core.util.BsonUtil;
import com.hypixel.hytale.server.core.util.Config;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import local.hyinit.verify.HyinitLaunchState;
import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonString;

public final class ConfigUpgradeRegression {
    private static final String PLUGIN = "cc.irori.refixes.early.RefixesMixinPlugin";
    private static final String OPTIONS = "cc.irori.refixes.early.EarlyOptions";
    private static final String NOTE = "[Refixes] Refixes.json: ";
    private static final Path FILE = Path.of("mods/IroriPowered_Refixes/Refixes.json");
    private static final Path BACKUP = Path.of("mods/IroriPowered_Refixes/Refixes.json.bak");
    private static final List<String> BACKPORTS =
            List.of("ModelParticleScale", "ShutdownRemoval", "ShutdownSaveFailure", "StaticLayers");
    private static final Map<String, String> RETIRED = new TreeMap<>(Map.of(
            "Optimizations.SkipEmptyLightSections", "Hytale 0.8.0-pre.7 skips empty light sections itself",
            "Optimizations.NPCComponentType",
                    "it replaced one map lookup with three volatile reads and was measured at 0.8% CPU in a scenario"
                            + " stock Hytale never runs",
            "Correctness.WorldRetirement",
                    "it kept a removed world's folder reserved until its thread ended, so a world thread that never"
                            + " ended blocked that world name until a restart. Hytale 0.8 waits for the world's"
                            + " shutdown instead",
            "Compatibility.Watchdog",
                    "it served the watchdog's world restart, which is removed. Hytale reloads a crashed world that"
                            + " has a CrashRecovery block in its config, and the default world through"
                            + " Defaults.CrashRecovery"));
    private static final String IN_HYTALE_08 =
            "Hytale 0.8.0 has this fix itself, and Refixes no longer supports Hytale 0.7";
    private static final String VISIBILITY_NO_GAIN =
            "it patched only the visible entity collection, a small part of entity tracking, with no measured gain"
                    + " on a stock server, and Hytale 0.8.0-pre.8 replaced that code";
    private static final String LIGHT_NO_GAIN =
            "it gave no measured gain and raised lighting CPU on Hytale 0.8 and 0.9";

    static {
        RETIRED.put("Tuning.CylinderVisibility", VISIBILITY_NO_GAIN);
        RETIRED.put("Experimental.Parallel.CollectVisible", VISIBILITY_NO_GAIN);
        RETIRED.put("Optimizations.LightNeutralBlocks", LIGHT_NO_GAIN);
        RETIRED.put("Optimizations.SkipUnchangedLightSaves", LIGHT_NO_GAIN);
        RETIRED.put("Compatibility.ChunkLoader",
                "Hytale 0.8.0-pre.8 unloads the loaded sections of a column in /chunk unload itself");
        for (String key : List.of(
                "Optimizations.RocksDbCompression",
                "Optimizations.SoundHeaderValidation",
                "Tuning.WorldHeightBounds",
                "Recovery.WorldMapTracker"))
            RETIRED.put(key, IN_HYTALE_08);
        for (String key : List.of(
                "PacketAdapters", "RocksDbFlush", "WorldGenReload", "WorldMapPacing", "WorldMapCache", "EntityModule",
                "TeleportInstanceInteraction", "TickingThreadStop", "SerializableArchetype", "StoredFlockSaving",
                "FluidChangeSaving", "FluidRelightSection", "ServerConfigSaveChain", "TickingThreadAbandon",
                "WorldTaskQueueClose", "ServerShutdownWatchdog", "WorldMapTickingStop", "UniverseDeletedCleanup",
                "MountMovementTeleport", "CommonAssetHashCleanup", "ObjectiveEntityRemoval", "FluidDropSection",
                "SoundChannelEncoding", "MessageSelect", "ServerManagerShutdown", "EntitySectionLoad",
                "PrefabPasteLoaded", "MapMarkerLocking", "PortalDeviceWorldClose", "RocksDbColumnRemoval",
                "RocksDbScanBounds"))
            RETIRED.put("Correctness." + key, IN_HYTALE_08);
        RETIRED.put("Correctness.WorldEventSaving",
                "Hytale 0.8.0 saves world events in order itself, and Refixes no longer supports Hytale 0.7");
        RETIRED.put("Correctness.WorldReopenGuard", "Hytale 0.8.0 keeps a world name reserved until the world has"
                + " stopped, and Refixes no longer supports Hytale 0.7");
        for (String key : BACKPORTS) RETIRED.put("Backports." + key, IN_HYTALE_08);
    }

    private static final Set<String> FORMER_OFF = Set.of(
            "Optimizations.SkipEmptyLightSections",
            "Optimizations.NPCComponentType",
            "Correctness.WorldRetirement",
            "Tuning.CylinderVisibility",
            "Experimental.Parallel.CollectVisible",
            "Optimizations.RocksDbCompression",
            "Tuning.WorldHeightBounds",
            "Recovery.WorldMapTracker",
            "Optimizations.LightNeutralBlocks",
            "Optimizations.SkipUnchangedLightSaves");
    private static final String GROUPED = NOTE + "Removed ";
    private static final String GROUPED_END =
            ". They do nothing in this Refixes, see Removed settings in the docs for what replaces them";
    private static final String MERGED_REASON = " (setup pacing is now part of Mixins.Correctness.OutgoingQueueLimits";

    public static void main(String[] args) throws Exception {
        HyinitLaunchState.prime();
        require(!UnknownBlockCleanerConfig.get().getValue(UnknownBlockCleanerConfig.ENABLED), "Destructive cleaner enabled by default");
        require(!TickThrottledCleanupConfig.get().getValue(TickThrottledCleanupConfig.LEGACY_CLEANUP), "Unowned legacy cleanup enabled by default");
        Files.createDirectories(FILE.getParent());
        Path fixtures = Path.of(System.getProperty("refixes.fixtures"));
        String own = "0.8.0-beta.1";
        String other = "0.6.1";

        String published = Files.readString(fixtures.resolve(own).resolve("Refixes.json"));
        requireNotes(start(published), fullListNotes(parse(published)), "the default Refixes " + own + " config");
        require(leaves(read()).equals(overrides(migrated(parse(published)))),
                "The default Refixes " + own + " config must keep exactly its changed switches: " + Files.readString(FILE));
        require(Files.readString(BACKUP).equals(published), "The file that the first rewrite replaced was not backed up");
        String saved = Files.readString(FILE);
        requireQuiet(load(), "the second start of a Refixes " + own + " config");
        require(Files.readString(FILE).equals(saved), "The second start rewrote a Refixes " + own + " config");
        require(Files.readString(BACKUP).equals(published), "A start that changes nothing replaced the backup");

        JsonObject changed = read();
        changed.addProperty("OtherServerVersions", "AllNewerVersions");
        set(changed, "Mixins.Correctness.MountPlugin", false);
        set(changed, "Mixins.Optimizations.SpawnManagerRecalc", true);
        set(changed, "Mixins.Tuning.TickWait", false);
        requireQuiet(start(changed.toString()), "a changed Refixes " + own + " config");
        require(Files.readString(FILE).equals(changed.toString()), "A start that changes nothing rewrote the owner's file");
        require(Files.readString(BACKUP).equals(published), "A start that changes nothing replaced the backup");

        JsonObject otherLine = parse(Files.readString(fixtures.resolve(other).resolve("Refixes.json")));
        otherLine.getAsJsonObject("Mixins").getAsJsonObject("Correctness").addProperty("WorldTransfer", false);
        requireNotes(start(otherLine.toString()), fullListNotes(otherLine), "a Refixes " + other + " config moved to this Hytale line");
        require(leaves(read()).equals(overrides(migrated(otherLine))),
                "A Refixes " + other + " config moved to this Hytale line must keep exactly its changed switches: "
                        + Files.readString(FILE));
        require(!Files.readString(FILE).contains("MarkerAddRemoveSystem"), "A switch at its default was written");
        require(!Files.readString(FILE).contains("PacketAdapters"), "A retired switch was written");

        String release = Files.readString(fixtures.resolve("0.9.0").resolve("Refixes.json"));
        String releaseLog = start(release);
        requireNotes(releaseLog, fullListNotes(parse(release)), "the Refixes 0.9.0 config");
        require(notes(releaseLog) == 2 && groupedLine(releaseLog).contains("Mixins.Compatibility.Watchdog"),
                "The Refixes 0.9.0 config must log its retired settings in one grouped line:\n" + releaseLog);

        for (String fixture : List.of("0.6.1", "0.9.0")) {
            JsonObject old = parse(Files.readString(fixtures.resolve(fixture).resolve("Refixes.json")));
            JsonObject backports = old.getAsJsonObject("Mixins").getAsJsonObject("Backports");
            for (String key : BACKPORTS) backports.addProperty(key, false);
            String what = "a Refixes " + fixture + " config with every Backports switch off";
            String oldJson = old.toString();
            String oldLog = start(oldJson);
            requireNotes(oldLog, fullListNotes(old), what);
            String grouped = groupedLine(oldLog);
            for (String key : List.of(
                    "Mixins.Correctness.PacketAdapters",
                    "Mixins.Tuning.WorldHeightBounds",
                    "Mixins.Correctness.WorldReopenGuard",
                    "Mixins.Correctness.SetupPacing"))
                require(grouped.contains(key) && oldLog.lines().noneMatch(line -> line.startsWith(NOTE + "Removed retired setting " + key)),
                        what + " must list " + key + " at its former default in the grouped line only:\n" + oldLog);
            require(oldLog.lines().noneMatch(line -> line.contains("Ignored unknown settings")
                            && RETIRED.keySet().stream().anyMatch(key -> line.contains("Mixins." + key))),
                    "A retired switch of " + what + " was reported as unknown:\n" + oldLog);
            JsonObject retiredMixins = read().getAsJsonObject("Mixins");
            require(!retiredMixins.has("Backports"), "The Backports section stayed in " + what + ": " + retiredMixins);
            for (String key : BACKPORTS)
                require(at(retiredMixins, "Correctness." + key) == null,
                        "A retired Backports switch of " + what + " was moved: " + retiredMixins);
            require(leaves(read()).equals(overrides(migrated(parse(oldJson)))),
                    what + " must keep exactly its changed switches: " + Files.readString(FILE));
            require(Files.readString(BACKUP).equals(oldJson), "The rewrite of " + what + " was not backed up");
            String rewritten = Files.readString(FILE);
            requireQuiet(load(), "the second start of " + what);
            require(Files.readString(FILE).equals(rewritten), "The second start rewrote " + what);
            require(Files.readString(BACKUP).equals(oldJson), "The second start of " + what + " replaced the backup");
        }

        String invalidOld = start("{\"Mixins\":{\"Backports\":{\"StaticLayers\":\"no\"}}}");
        String invalidLine = NOTE + "Removed retired setting Mixins.Backports.StaticLayers=\"no\" (" + IN_HYTALE_08 + ")";
        require(notes(invalidOld) == 1 && invalidOld.contains(invalidLine),
                "A retired switch with a value that is not true or false must be removed in one line:\n" + invalidOld);
        require(!read().getAsJsonObject("Mixins").has("Backports"), "A retired invalid switch stayed in the file");

        String pacingOff = start("{\"Mixins\":{\"Correctness\":{\"SetupPacing\":false}}}");
        String limitsOff = NOTE + "Removed setting Mixins.Correctness.SetupPacing=false and set"
                + " Mixins.Correctness.OutgoingQueueLimits=false" + MERGED_REASON + ", which was off without it)";
        require(notes(pacingOff) == 1 && pacingOff.contains(limitsOff),
                "SetupPacing=false must turn the merged switch off in one line:\n" + pacingOff);
        expect(read().getAsJsonObject("Mixins"), "Correctness.OutgoingQueueLimits", false);
        require(!read().getAsJsonObject("Mixins").getAsJsonObject("Correctness").has("SetupPacing"),
                "The merged SetupPacing switch stayed in the file");
        require(!mixinEnabled("MixinQuicheChannel") && !mixinEnabled("MixinSetupAssetPacing"),
                "Queue limits or setup pacing applied although SetupPacing=false had turned the limits off");
        String pacingOn = start("{\"Mixins\":{\"Correctness\":{\"SetupPacing\":true,\"OutgoingQueueLimits\":false}}}");
        require(notes(pacingOn) == 1
                        && pacingOn.contains(GROUPED + "retired settings: Mixins.Correctness.SetupPacing" + GROUPED_END),
                "SetupPacing=true must be removed in the grouped line:\n" + pacingOn);
        expect(read().getAsJsonObject("Mixins"), "Correctness.OutgoingQueueLimits", false);
        require(!mixinEnabled("MixinSetupAssetPacing"), "Setup pacing applied without the queue limits");

        requireQuiet(start("{}"), "an empty config");
        require(Files.readString(FILE).equals("{}"), "An empty config was filled in: " + Files.readString(FILE));
        String one = "{\"Mixins\":{\"Correctness\":{\"WorldTransfer\":false}}}";
        requireQuiet(start(one), "a config with one switch");
        require(Files.readString(FILE).equals(one), "A config with one switch was rewritten: " + Files.readString(FILE));
        String restored = "{\"Mixins\":{\"Optimizations\":{\"RepulsionTicker\":true,\"RepulsionNeighbors\":true},"
                + "\"Compatibility\":{\"UnknownBlockCleaner\":false}}}";
        requireQuiet(start(restored), "a config with the repulsion switches on and the cleaner hook off");
        require(Files.readString(FILE).equals(restored),
                "Saved repulsion and cleaner hook settings were not kept: " + Files.readString(FILE));
        require(mixinEnabled("MixinRepulsionTicker") && mixinEnabled("MixinRepulsionNeighbors"),
                "RepulsionTicker=true and RepulsionNeighbors=true did not apply their patches");

        String unknown = start("{\"Mixins\":{\"Typo\":{\"Foo\":true},\"Correctness\":{\"MountPlugn\":false}}}");
        String named = NOTE + "Ignored unknown settings that stay in the file: Mixins.Typo.Foo, Mixins.Correctness.MountPlugn";
        require(notes(unknown) == 1 && unknown.contains(named), "Unknown settings must be named in one line:\n" + unknown);
        expect(read().getAsJsonObject("Mixins"), "Typo.Foo", true);
        expect(read().getAsJsonObject("Mixins"), "Correctness.MountPlugn", false);
        saved = Files.readString(FILE);
        require(notes(load()) == 1, "The second start must name the unknown settings in one line again");
        require(Files.readString(FILE).equals(saved), "The second start rewrote a config with unknown settings");

        String twice = start("{\"Mixins\":{\"Correctness\":{\"MountPlugin\":false,\"MountPlugin\":true}},\"Mixins\":"
                + "{\"Correctness\":{\"MountPlugin\":false,\"MountPlugin\":true}}}");
        String duplicated = NOTE + "Used the last value of settings set more than once: Mixins.Correctness.MountPlugin,"
                + " Mixins";
        require(notes(twice) == 1 && twice.contains(duplicated), "Settings set more than once must be named in one line:\n" + twice);
        require(mixinEnabled("MixinMountPlugin"), "A switch set more than once did not use its last value");

        String invalid = start("{\"OtherServerVersions\":\"Sometimes\",\"Mixins\":{\"Correctness\":{\"MountPlugin\":\"no\"},\"Tuning\":7}}");
        for (String line : new String[] {
            "Replaced invalid value OtherServerVersions=\"Sometimes\" with the default",
            "Replaced invalid value Mixins.Correctness.MountPlugin=\"no\" with the default",
            "Replaced invalid value Mixins.Tuning=7 with the default"
        }) require(invalid.contains(NOTE + line), "Missing line: " + line + "\n" + invalid);
        require(!read().has("OtherServerVersions"), "An invalid OtherServerVersions stayed");
        require(!read().getAsJsonObject("Mixins").getAsJsonObject("Correctness").has("MountPlugin"), "An invalid switch stayed");
        require(!read().getAsJsonObject("Mixins").has("Tuning"), "An invalid section stayed");

        String old = "{\"Mixins\":{\"Optimizations\":{\"KDTree\":true},\"Experimental\":{\"Parallel\":{\"Steering\":true}},"
                + "\"Crashfixes\":{\"MountPlugin\":true},\"Helpers\":{\"World\":true}},\"HypixelServices\":{\"LiveConfig\":true}}";
        String oldLayout = start(old);
        require(notes(oldLayout) == 2 && oldLayout.contains(NOTE + "This file is from a Refixes older than 0.6.0."),
                "A Refixes 0.5.0 config must be named in one line, its other unknown keys in another:\n" + oldLayout);
        require(oldLayout.contains(NOTE + "Ignored unknown settings that stay in the file: HypixelServices,"
                        + " Mixins.Optimizations.KDTree, Mixins.Experimental.Parallel.Steering"),
                "A Refixes 0.5.0 config hid its unknown keys outside the old sections:\n" + oldLayout);
        require(leaves(read()).entrySet().containsAll(leaves(parse(old)).entrySet()), "A Refixes 0.5.0 config lost a value");
        require(mixinEnabled("MixinMountPlugin"), "A Refixes 0.5.0 config turned off a switch it does not name");

        require(TickThrottled.CODEC.decode(new BsonDocument(), new ExtraInfo()) != null, "Saved ownership marker no longer decodes");
        Path isolated = Files.createTempDirectory("refixes-runtime-config-");
        Path mixinConfig = isolated.resolve("Refixes.json");
        String mixinJson = "{\"Mixins\":{\"Features\":{\"SharedInstances\":true,\"CustomPolicy\":true}}}";
        Files.writeString(mixinConfig, mixinJson);
        for (int restart = 0; restart < 3; restart++) {
            Config<RefixesConfig> nativeConfig = new Config<>(isolated, "config", RefixesConfig.get().getCodec());
            nativeConfig.load().join();
            save(isolated, nativeConfig);
            require(Files.readString(mixinConfig).equals(mixinJson), "Runtime config save changed early mixin settings");
            require(Files.isRegularFile(isolated.resolve("config.json")), "Native runtime config file was not saved");
        }
        Path typo = isolated.resolve("config.json");
        Files.writeString(typo, "{\"Runtime\":{\"Tuning\":{\"AiTickThrotler\":{}}},\"Early\":{},\"Extra\":1}");
        List<String> unknownKeys = UnknownConfigKeys.decode(typo, RefixesConfig.get().getCodec()).unknownKeys();
        require(unknownKeys.equals(List.of("Runtime.Tuning.AiTickThrotler", "Extra")),
                "Unknown config.json keys must be named with their full path: " + unknownKeys);
        require(UnknownConfigKeys.decode(isolated.resolve("missing.json"), RefixesConfig.get().getCodec()).unknownKeys().isEmpty(),
                "A missing config.json has no unknown keys");
        Files.writeString(typo, "{\"Runtime\":{\"Recovery\":{\"UnknownBlockCleaner\":{\"Enabled\":true},"
                + "\"Watchdog\":{\"AutoRestartWorlds\":true,\"RestartSaveTimeoutMs\":1,"
                + "\"AutoRestartingWorldFilter\":[]}}},\"Early\":{\"CylinderVisibility\":{\"HeightMultiplier\":2.0}}}");
        unknownKeys = UnknownConfigKeys.decode(typo, RefixesConfig.get().getCodec()).unknownKeys();
        require(Set.copyOf(unknownKeys).equals(UnknownConfigKeys.RETIRED.keySet()),
                "Every retired config.json setting must be found under its retired name: " + unknownKeys);
        String cleaner = "{\"Enabled\":true,\"ScanFluids\":true,\"ScanContainers\":true,\"ScanPlayerInventories\":true,"
                + "\"Exclude\":[\"dynamicseasons:\"],\"BudgetMs\":5,\"IntervalMs\":100}";
        Files.writeString(typo, "{\"Runtime\":{\"Recovery\":{\"UnknownBlockCleaner\":" + cleaner + "}}}");
        require(UnknownConfigKeys.decode(typo, RefixesConfig.get().getCodec()).unknownKeys().isEmpty(),
                "Saved unknown block cleaner settings were reported as unknown or retired");
        Config<RefixesConfig> cleanerConfig = new Config<>(isolated, "config", RefixesConfig.get().getCodec());
        cleanerConfig.load().join();
        save(isolated, cleanerConfig);
        require(parse(Files.readString(typo)).getAsJsonObject("Runtime").getAsJsonObject("Recovery")
                        .get("UnknownBlockCleaner").equals(parse(cleaner)),
                "A config.json save dropped or changed the unknown block cleaner settings: " + Files.readString(typo));
        verifyCrashRecoveryNotice(fixtures.resolve("0.9.0").resolve("config.json"), isolated.resolve("config.json"));
        verifyStreamingUpgrade(typo);
        System.out.println("ConfigUpgradeRegression passed");
    }

    private static void save(Path directory, Config<RefixesConfig> config) {
        BsonUtil.writeDocument(
                        directory.resolve("config.json"),
                        RefixesConfig.get().getCodec().encode(config.get(), new ExtraInfo()))
                .join();
    }

    private static void verifyStreamingUpgrade(Path file) throws Exception {
        for (int legacy : new int[]{40, 0, 20, -1, 150}) {
            for (Integer explicit : new Integer[]{null, 120, 0, 61}) {
                JsonObject early = new JsonObject();
                if (explicit != null) early.addProperty("MaxSectionsPerTickCubic", explicit);
                early.addProperty("MaxSectionsPerTick", legacy);
                JsonObject root = new JsonObject();
                root.add("Early", early);
                Files.writeString(file, root.toString());
                int expected = explicit != null ? explicit : (legacy == 40 ? 120 : legacy);
                for (int restart = 0; restart < 2; restart++) {
                    EarlyConfig.get().setValue(EarlyConfig.MAX_SECTIONS_PER_TICK_CUBIC, 120);
                    var codec = RefixesConfig.get().getCodec();
                    UnknownConfigKeys.decode(file, codec);
                    require(EarlyConfig.get().getValue(EarlyConfig.MAX_SECTIONS_PER_TICK_CUBIC) == expected,
                            "wrong upgraded cubic rate for " + root + " at restart " + restart);
                    require(EarlyConfig.get().getValue(EarlyConfig.MAX_SECTIONS_PER_TICK) == legacy,
                            "column rate was overwritten for " + root);
                    com.hypixel.hytale.server.core.util.BsonUtil.writeDocument(
                            file, codec.encode(RefixesConfig.get(), new ExtraInfo())).join();
                    require(parse(Files.readString(file)).getAsJsonObject("Early").get("MaxSectionsPerTickCubic").getAsInt() == expected,
                            "the upgraded cubic limit was not persisted for " + root);
                }
            }
        }
    }

    private static void verifyCrashRecoveryNotice(Path published, Path file) throws Exception {
        JsonObject runtime = parse(Files.readString(published));
        Files.writeString(file, runtime.toString());
        String retiredKeys = String.join(", ", UnknownConfigKeys.RETIRED.keySet().stream().sorted().toList());
        String grouped = "Removed retired settings: " + retiredKeys + GROUPED_END;
        UnknownConfigKeys.Report report = UnknownConfigKeys.report(UnknownConfigKeys.decode(file, RefixesConfig.get().getCodec()));
        require(report.lines(true).equals(List.of(grouped)) && !report.typo() && report.restartFilter() == null,
                "The default Refixes 0.9.0 config.json must log one grouped line: " + report);
        require(report.lines(false).equals(List.of("Ignored" + grouped.substring("Removed".length())
                        + ". The file is unchanged on this start")),
                "A config.json that was not saved must not say its retired settings were removed: " + report);
        JsonObject legacy = runtime.deepCopy();
        legacy.getAsJsonObject("Runtime").getAsJsonObject("Recovery").getAsJsonObject("Watchdog")
                .addProperty("RestartSaveTimeoutMs", 1);
        Files.writeString(file, legacy.toString());
        report = UnknownConfigKeys.report(UnknownConfigKeys.decode(file, RefixesConfig.get().getCodec()));
        require(report.lines(true).size() == 2
                        && report.lines(true).getFirst().startsWith("Removed retired setting"
                                + " Runtime.Recovery.Watchdog.RestartSaveTimeoutMs (")
                        && report.lines(true).get(1).startsWith("Removed retired settings: ")
                        && !report.lines(true).get(1).contains("Watchdog.RestartSaveTimeoutMs,"),
                "A changed retired config.json setting must get its own line: " + report.lines(true));
        require(CrashRecoveryNotice.restartFilter(JsonParser.parseString(Files.readString(file))) == null,
                "The default Refixes 0.9.0 config.json has AutoRestartWorlds off and must not warn");
        JsonObject watchdog = runtime.getAsJsonObject("Runtime").getAsJsonObject("Recovery").getAsJsonObject("Watchdog");
        watchdog.addProperty("AutoRestartWorlds", true);
        Files.writeString(file, runtime.toString());
        List<String> filter = CrashRecoveryNotice.restartFilter(JsonParser.parseString(Files.readString(file)));
        require(filter != null && filter.isEmpty(), "AutoRestartWorlds=true with the empty filter must warn: " + filter);
        report = UnknownConfigKeys.report(UnknownConfigKeys.decode(file, RefixesConfig.get().getCodec()));
        require(report.lines(true).equals(List.of(grouped)) && filter.equals(report.restartFilter()),
                "AutoRestartWorlds=true must leave the grouped line alone and get the separate warning: " + report);
        CrashRecoveryConfig server = new CrashRecoveryConfig();
        List<CrashRecoveryNotice.Loaded> loaded = List.of(
                new CrashRecoveryNotice.Loaded("default", null, false),
                new CrashRecoveryNotice.Loaded("survival", null, false),
                new CrashRecoveryNotice.Loaded("instance-Dungeon-1", null, true),
                new CrashRecoveryNotice.Loaded("arena", crashRecovery(new BsonDocument()), false),
                new CrashRecoveryNotice.Loaded("creative", crashRecovery(new BsonDocument("Mode", new BsonString("None"))), false),
                new CrashRecoveryNotice.Loaded("lobby", crashRecovery(new BsonDocument("Mode", new BsonString("Shutdown"))), false),
                new CrashRecoveryNotice.Loaded("hub", crashRecovery(new BsonDocument("Mode", new BsonString("Reload"))
                        .append("MaxAttempts", new BsonInt32(5)).append("Fallback", new BsonString("None"))), false));
        CrashRecoveryNotice.Coverage coverage = CrashRecoveryNotice.coverage(loaded, filter, "default", true, server, false);
        require(coverage.stranded().equals(List.of("creative", "survival")),
                "A world without a CrashRecovery block or with Mode None stays down after a crash: " + coverage);
        require(coverage.shutsDown().equals(List.of("arena", "lobby")),
                "A CrashRecovery block with Mode Shutdown or without Fallback shuts down the server: " + coverage);
        require(coverage.notLoaded().isEmpty(), "The empty filter names no world: " + coverage);
        String line = CrashRecoveryNotice.line(coverage);
        require(line.contains("These worlds now stay down after a crash: creative, survival.")
                        && line.contains("These worlds now shut down the whole server after a crash, at once or when"
                                + " their reloads run out: arena, lobby.")
                        && line.contains("add " + CrashRecoveryNotice.RECOMMENDED + " to the config.json of each of them")
                        && !line.contains("\"CrashRecovery\": {} "),
                "The warning must name the worlds and recommend Reload, 5 attempts and Fallback None: " + line);
        require(CrashRecoveryNotice.coverage(loaded, filter, "default", false, server, false).stranded()
                        .equals(List.of("creative", "survival")),
                "A default world that Hytale reloads through Defaults.CrashRecovery must not be listed: " + coverage);
        CrashRecoveryConfig serverShutdown = crashRecovery(new BsonDocument("Mode", new BsonString("Shutdown")));
        require(CrashRecoveryNotice.coverage(loaded, filter, "default", false, serverShutdown, false).shutsDown()
                        .contains("default"),
                "A default world that the server config shuts down on must be listed when the watchdog restarted it");
        JsonArray names = new JsonArray();
        names.add("arena");
        names.add(" instance-Dungeon-1 ");
        names.add("Hub");
        names.add("mines");
        watchdog.add("AutoRestartingWorldFilter", names);
        Files.writeString(file, runtime.toString());
        filter = CrashRecoveryNotice.restartFilter(JsonParser.parseString(Files.readString(file)));
        coverage = CrashRecoveryNotice.coverage(loaded, filter, "default", true, server, false);
        require(coverage.stranded().isEmpty() && coverage.shutsDown().equals(List.of("arena"))
                        && coverage.notLoaded().equals(List.of("mines")),
                "A set filter restarted only the worlds it named, and unloaded names are reported apart: " + coverage);
        require(CrashRecoveryNotice.line(new CrashRecoveryNotice.Coverage(List.of(), List.of(), List.of()))
                        .contains("Every loaded world that the setting restarted is reloaded after a crash"),
                "Without uncovered worlds the warning must say that nothing is left uncovered");
        Path pending = file.resolveSibling("pending").resolve(CrashRecoveryNotice.PENDING_FILE);
        require(filter.equals(CrashRecoveryNotice.pending(pending, filter)), "The notice must use the config filter");
        require(filter.equals(CrashRecoveryNotice.pending(pending, null)),
                "A start that ended before the notice was shown must leave it pending for the next start");
        CrashRecoveryNotice.shown(pending);
        require(CrashRecoveryNotice.pending(pending, null) == null, "A shown notice must not come back");
    }

    private static CrashRecoveryConfig crashRecovery(BsonDocument document) {
        return CrashRecoveryConfig.CODEC.decode(document, new ExtraInfo());
    }

    private static String start(String content) throws Exception {
        Files.writeString(FILE, content);
        return load();
    }

    private static String load() throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            Class<?> type = Class.forName(PLUGIN);
            type.getMethod("onLoad", String.class).invoke(type.getConstructor().newInstance(), "cc.irori.refixes.early.mixin");
        } finally {
            System.setOut(original);
        }
        String log = captured.toString(StandardCharsets.UTF_8);
        System.out.print(log.lines().filter(line -> !line.contains("[x]") && !line.contains("[ ]")).map(line -> line + "\n").reduce("", String::concat));
        return log;
    }

    private static Map<String, JsonElement> switchDefaults() throws Exception {
        Class<?> type = Class.forName(PLUGIN);
        Field toggles = type.getDeclaredField("TOGGLES");
        toggles.setAccessible(true);
        Map<String, JsonElement> defaults = new TreeMap<>();
        for (Object toggle : (List<?>) toggles.get(null)) {
            Method path = toggle.getClass().getDeclaredMethod("jsonPath");
            Method enabled = toggle.getClass().getDeclaredMethod("defaultEnabled");
            path.setAccessible(true);
            enabled.setAccessible(true);
            defaults.put(String.join(".", (String[]) path.invoke(toggle)), new JsonPrimitive((boolean) enabled.invoke(toggle)));
        }
        return defaults;
    }

    private static boolean mixinEnabled(String simpleName) throws Exception {
        return (boolean) Class.forName(OPTIONS).getMethod("isMixinEnabled", String.class).invoke(null, simpleName);
    }

    private static long notes(String log) {
        return log.lines().filter(line -> line.startsWith(NOTE)).count();
    }

    private static List<String> expectedNotes(JsonObject config) {
        List<String> lines = new ArrayList<>();
        List<String> unchanged = new ArrayList<>();
        JsonObject mixins = config.getAsJsonObject("Mixins");
        for (Map.Entry<String, String> retired : RETIRED.entrySet()) {
            JsonElement value = at(mixins, retired.getKey());
            if (value == null) continue;
            boolean formerDefault = !FORMER_OFF.contains(retired.getKey());
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() && value.getAsBoolean() == formerDefault)
                unchanged.add("Mixins." + retired.getKey());
            else
                lines.add(NOTE + "Removed retired setting Mixins." + retired.getKey() + "=" + value + " ("
                        + retired.getValue() + ")");
        }
        JsonObject correctness = mixins.getAsJsonObject("Correctness");
        JsonElement pacing = correctness.get("SetupPacing");
        if (pacing != null) {
            JsonElement limits = correctness.get("OutgoingQueueLimits");
            boolean turnsOff = !pacing.getAsBoolean() && (limits == null || limits.getAsBoolean());
            if (turnsOff)
                lines.add(NOTE + "Removed setting Mixins.Correctness.SetupPacing=false and set"
                        + " Mixins.Correctness.OutgoingQueueLimits=false" + MERGED_REASON + ", which was off without it)");
            else unchanged.add("Mixins.Correctness.SetupPacing");
        }
        if (!unchanged.isEmpty())
            lines.add(GROUPED + "retired settings: "
                    + String.join(", ", unchanged.stream().sorted().toList()) + GROUPED_END);
        return lines;
    }

    private static String groupedLine(String log) {
        return log.lines()
                .filter(line -> line.startsWith(GROUPED) && line.endsWith(GROUPED_END))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing the grouped retired settings line:\n" + log));
    }

    private static List<String> fullListNotes(JsonObject config) throws Exception {
        List<String> lines = new ArrayList<>(expectedNotes(config));
        JsonObject migrated = migrated(config.deepCopy());
        int defaults = leaves(migrated).size() - overrides(migrated).size();
        lines.add(NOTE + "Removed " + defaults + " settings that equal their defaults.");
        return lines;
    }

    private static Map<String, JsonElement> overrides(JsonObject migrated) throws Exception {
        Map<String, JsonElement> defaults = switchDefaults();
        defaults.put("OtherServerVersions", new JsonPrimitive("SameMinorVersion"));
        Map<String, JsonElement> kept = leaves(migrated);
        kept.entrySet().removeIf(entry -> entry.getValue().equals(defaults.get(entry.getKey())));
        return kept;
    }

    private static void set(JsonObject root, String path, boolean value) {
        String[] parts = path.split("\\.");
        JsonObject current = root;
        for (int i = 0; i < parts.length - 1; i++) {
            if (!(current.get(parts[i]) instanceof JsonObject)) current.add(parts[i], new JsonObject());
            current = current.getAsJsonObject(parts[i]);
        }
        current.addProperty(parts[parts.length - 1], value);
    }

    private static void requireNotes(String log, List<String> lines, String what) {
        require(notes(log) == lines.size() && lines.stream().allMatch(log::contains),
                "Starting with " + what + " must log exactly " + lines + ":\n" + log);
    }

    private static JsonObject migrated(JsonObject config) {
        JsonObject mixins = config.getAsJsonObject("Mixins");
        for (String retired : RETIRED.keySet()) {
            String[] path = retired.split("\\.");
            JsonObject parent = at(mixins, retired.substring(0, retired.lastIndexOf('.'))) instanceof JsonObject object
                    ? object
                    : null;
            if (parent == null || parent.remove(path[path.length - 1]) == null) continue;
            if (path.length > 2 && parent.isEmpty()) mixins.getAsJsonObject(path[0]).remove(path[1]);
        }
        JsonElement pacing = mixins.getAsJsonObject("Correctness").remove("SetupPacing");
        if (pacing != null && !pacing.getAsBoolean())
            mixins.getAsJsonObject("Correctness").addProperty("OutgoingQueueLimits", false);
        if (mixins.get("Backports") instanceof JsonObject backports && backports.isEmpty()) mixins.remove("Backports");
        return config;
    }

    private static JsonElement at(JsonObject root, String path) {
        JsonElement current = root;
        for (String part : path.split("\\.")) {
            if (!(current instanceof JsonObject object)) return null;
            current = object.get(part);
        }
        return current;
    }

    private static void requireQuiet(String log, String what) {
        require(notes(log) == 0, "Starting with " + what + " logged a note:\n" + log);
    }

    private static JsonObject read() throws Exception {
        return parse(Files.readString(FILE));
    }

    private static JsonObject parse(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private static Map<String, JsonElement> leaves(JsonObject root) {
        Map<String, JsonElement> leaves = new TreeMap<>();
        collect(root, "", leaves);
        return leaves;
    }

    private static void collect(JsonObject object, String prefix, Map<String, JsonElement> leaves) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (entry.getValue().isJsonObject())
                collect(entry.getValue().getAsJsonObject(), prefix + entry.getKey() + ".", leaves);
            else leaves.put(prefix + entry.getKey(), entry.getValue());
        }
    }

    private static void expect(JsonObject mixins, String path, boolean expected) {
        JsonElement current = mixins;
        for (String part : path.split("\\.")) current = current.getAsJsonObject().get(part);
        require(current != null && current.isJsonPrimitive(), "Missing toggle " + path);
        require(current.getAsBoolean() == expected, "Toggle " + path + " expected " + expected + " but was " + current);
    }
}
