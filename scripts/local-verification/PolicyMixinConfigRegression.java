package local.refixes.policy;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.hyinit.LoaderDiagnostics;
import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.version.HytaleLine;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import local.hyinit.verify.HyinitLaunchState;

public final class PolicyMixinConfigRegression {

    private static final String PLUGIN = "cc.irori.refixes.early.RefixesMixinPlugin";
    private static final String OPTIONS = "cc.irori.refixes.early.EarlyOptions";
    private static final String CONFIG = "mods/IroriPowered_Refixes/Refixes.json";
    private static final String MIXIN_PACKAGE = "cc.irori.refixes.early.mixin";
    private static final String SERVER_VERSION = "refixes.policy.serverVersion";
    private static final String GENERATOR_ALL = """
            {"OtherServerVersions":"AllPatches","Mixins":{"Optimizations":{"GeneratorBufferCapacity":true}}}
            """;

    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            runChild(args[0]);
            return;
        }
        runInWorkingDirectory("policy");
        runInWorkingDirectory("malformed");
        runInWorkingDirectory("missing");
        runInWorkingDirectory("mapping");
        runInWorkingDirectory("explicit");
        runInWorkingDirectory("adaptive");
        runInWorkingDirectory("storage-dependency");
        runInWorkingDirectory("transfer-dependency");
        runInWorkingDirectory("misplaced-runtime");
        runInWorkingDirectory("reload");
        runInWorkingDirectory("failed-write");
        runInWorkingDirectory("all-disabled");
        runInWorkingDirectory("version-dropped-line", "0.7.7");
        runInWorkingDirectory("version-dropped-line-all", "0.7.7");
        runInWorkingDirectory("version-older-08", "0.8.0-pre.7");
        runInWorkingDirectory("version-older-backports", "0.8.0-pre.7");
        runInWorkingDirectory("version-never-backports", "0.8.999999");
        runInWorkingDirectory("version-older-allowed-unchanged", "0.8.0-pre.7");
        runInWorkingDirectory("version-older-legacy-false", "0.8.0-pre.7");
        runInWorkingDirectory("version-accepted", HytaleLine.V08.target());
        runInWorkingDirectory("version-accepted", HytaleLine.V09.target());
        runInWorkingDirectory("version-accepted", HytaleLine.V09.target() + ".1");
        runInWorkingDirectory("version-incompatible-generator", HytaleLine.V08.target());
        runInWorkingDirectory("version-incompatible-generator", "0.8.0-pre.7");
        runInWorkingDirectory("version-newer-minor", "0.10.0");
        runInWorkingDirectory("version-unreadable", HytaleLine.V08.target() + ".1");
        runInWorkingDirectory("version-newer-minor", "0.10.0-pre.1");
        runInWorkingDirectory("version-unreadable-all", HytaleLine.V08.target() + ".1");
        runInWorkingDirectory("version-never", "0.8.999999");
        runInWorkingDirectory("version-never-lowercase", "0.8.999999");
        runInWorkingDirectory("version-invalid-logged", "0.10.0");
        runInWorkingDirectory("version-override-new-key", "0.8.0-pre.7");
        runInWorkingDirectory("version-override-dependency", "0.8.999999");
        runInWorkingDirectory("version-unchanged-unavailable", "0.8.999999");
        runInWorkingDirectory("version-unchanged-unavailable-all", "0.10.0");
        runInWorkingDirectory("version-unchanged-newer-pre-release", "0.10.0-pre.1");
        System.out.println("PASS early mixin policy configuration regressions");
    }

    private static void runInWorkingDirectory(String scenario) throws Exception {
        runInWorkingDirectory(scenario, null);
    }

    private static void runInWorkingDirectory(String scenario, String serverVersion) throws Exception {
        runInWorkingDirectory(Files.createTempDirectory("refixes-policy-"), scenario, serverVersion);
    }

    private static void runInWorkingDirectory(Path workingDirectory, String scenario, String serverVersion)
            throws Exception {
        String classPath = absoluteClassPath();
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString()));
        if (serverVersion != null) {
            Path stub = serverStub(workingDirectory, serverVersion, scenario.equals("version-incompatible-generator"));
            classPath = stub + System.getProperty("path.separator") + classPath;
            command.add("-D" + SERVER_VERSION + "=" + serverVersion);
        }
        command.addAll(List.of("-cp", classPath, PolicyMixinConfigRegression.class.getName(), scenario));
        Process process = new ProcessBuilder(command)
                .directory(workingDirectory.toFile())
                .inheritIO()
                .start();
        int status = process.waitFor();
        if (status != 0) {
            throw new AssertionError("Policy scenario failed: " + scenario
                    + (serverVersion == null ? "" : " on " + serverVersion) + " (exit " + status + ")");
        }
    }

    private static Path serverStub(Path directory, String version, boolean incompatibleGenerator) throws Exception {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.IMPLEMENTATION_VERSION, version);
        Path jar = directory.resolve("server-version-" + version + ".jar");
        try (InputStream main = PolicyMixinConfigRegression.class.getResourceAsStream("/com/hypixel/hytale/Main.class");
                JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
            require(main != null, "Hytale server must be on the regression classpath");
            output.putNextEntry(new JarEntry("com/hypixel/hytale/Main.class"));
            main.transferTo(output);
            output.closeEntry();
            if (incompatibleGenerator) {
                String generator = "com/hypixel/hytale/builtin/hytalegenerator/engine/chunkgenerator/StagedChunkGenerator";
                try (InputStream incompatible = PolicyMixinConfigRegression.class.getResourceAsStream("/" + generator + ".class")) {
                    output.putNextEntry(new JarEntry(generator + "$Builder.class"));
                    incompatible.transferTo(output);
                    output.closeEntry();
                }
            }
        }
        return jar;
    }

    private static String absoluteClassPath() {
        return String.join(
                System.getProperty("path.separator"),
                Arrays.stream(System.getProperty("java.class.path").split(System.getProperty("path.separator")))
                        .map(entry -> Path.of(entry).toAbsolutePath().normalize().toString())
                        .toList());
    }

    private static void runChild(String scenario) throws Exception {
        HyinitLaunchState.prime();
        Path config = Path.of(CONFIG);
        if (!scenario.equals("missing")) Files.createDirectories(config.getParent());
        switch (scenario) {
            case "malformed" -> verifyMalformedConfig(config);
            case "missing" -> verifyMissingConfig(config);
            case "policy" -> verifyPolicyAndSerialization(config);
            case "mapping" -> verifyMapping();
            case "explicit" -> verifyExplicitSelection(config);
            case "adaptive" -> verifyAdaptiveStreaming(config);
            case "storage-dependency" -> verifyDependency(config,
                    "{\"Mixins\":{\"Features\":{\"SharedInstances\":true,\"SharedInstanceStorage\":false}}}",
                    "Mixins.Features.SharedInstances", "Mixins.Features.SharedInstanceStorage", "MixinInstancesPlugin");
            case "transfer-dependency" -> verifyTransferDependency(config);
            case "misplaced-runtime" -> verifyMisplacedRuntime(config);
            case "reload" -> verifyReload(config);
            case "failed-write" -> verifyFailedWrite(config);
            case "all-disabled" -> verifyAllDisabled(config);
            case "version-accepted" -> verifyVersionAccepted(config);
            case "version-incompatible-generator" -> verifyIncompatibleGenerator(config);
            case "version-dropped-line" -> verifyVersionRejected(config, "{}",
                    "is older than " + HytaleLine.V08.target() + ", the version this Refixes build was made for. Early patches apply on older"
                            + " versions only when OtherServerVersions is AllPatches.");
            case "version-dropped-line-all" -> verifyVersionRejected(config, GENERATOR_ALL,
                    "is older than " + HytaleLine.V08.target() + ", the version this Refixes build was made for.");
            case "version-older-08" -> verifyVersionRejected(config, RETIRED_ONLY,
                    "is older than " + HytaleLine.V08.target() + ", the version this Refixes build was made for. Early patches apply on older"
                            + " versions only when OtherServerVersions is AllPatches.");
            case "version-older-backports" -> verifyBackportsKept(config,
                    "is older than " + HytaleLine.V08.target() + ", the version this Refixes build was made for.");
            case "version-never-backports" -> verifyBackportsKept(config, "OtherServerVersions is Never.");
            case "version-older-allowed-unchanged" -> verifyVersionRejected(config,
                    "{\"OtherServerVersions\":\"AllNewerVersions\"}",
                    "Early patches apply on older versions only when OtherServerVersions is AllPatches.");
            case "version-older-legacy-false" -> verifyVersionRejected(config,
                    "{\"AllowUnsupportedServerVersion\":false}",
                    "Refixes.json: Ignored unknown settings that stay in the file: AllowUnsupportedServerVersion");
            case "version-newer-minor" -> verifyVersionRejected(config, "{}",
                    "On versions after Hytale 0.9 early patches apply only when OtherServerVersions is"
                            + " AllNewerVersions or AllPatches.");
            case "version-unreadable" -> verifyVersionRejected(config, "{}",
                    "Refixes cannot compare the Hytale version " + serverVersion() + " with ");
            case "version-unreadable-all" -> verifyVersionRejected(config, GENERATOR_ALL,
                    "Refixes cannot compare the Hytale version " + serverVersion() + " with ");
            case "version-never" -> verifyVersionRejected(config,
                    "{\"OtherServerVersions\":\"Never\"}",
                    "OtherServerVersions is Never.");
            case "version-never-lowercase" -> verifyVersionRejected(config,
                    "{\"OtherServerVersions\":\"never\"}",
                    "OtherServerVersions is Never.");
            case "version-invalid-logged" -> verifyVersionRejected(config,
                    "{\"OtherServerVersions\":\"AllNewerVersion\"}",
                    "Refixes.json: Used the default for invalid value OtherServerVersions=\"AllNewerVersion\". The file is"
                            + " unchanged on this start");
            case "version-override-new-key" -> verifyVersionOverride(config,
                    """
                    {"OtherServerVersions":"allpatches","Mixins":{"Recovery":{"ShutdownSaveTimeout":true},
                     "Optimizations":{"GeneratorBufferCapacity":true}}}
                    """,
                    "Version gate overridden for Hytale 0.8.0-pre.7 by OtherServerVersions=AllPatches");
            case "version-override-dependency" -> verifyVersionOverrideDependency(config);
            case "version-unchanged-unavailable" -> verifyVersionUnchangedUnavailable(config, null);
            case "version-unchanged-unavailable-all" -> verifyVersionUnchangedUnavailable(config, "AllNewerVersions");
            case "version-unchanged-newer-pre-release" -> verifyVersionUnchangedApplied(config);
            default -> throw new IllegalArgumentException("Unknown scenario: " + scenario);
        }
    }

    private static void verifyPolicyAndSerialization(Path config) throws Exception {
        String original = """
                {
                  "Mixins": {
                    "Tuning": {"ChunkStreaming": false},
                    "Recovery": {"ShutdownSaveTimeout": true},
                    "Compatibility": {"DisableLiveConfig": true},
                    "Experimental": {"PathfindingBudget": true}
                  },
                  "Early": {"PathfindingMaxPathLength": 321},
                  "Runtime": {"Tuning": {"IdleWorldPause": {"Enabled": true}}},
                  "Other": {"Keep": "unchanged"}
                }
                """;
        Files.writeString(config, original, StandardCharsets.UTF_8);
        Files.writeString(config.resolveSibling("config.json"), """
                {"Runtime":{"Tuning":{"IdleWorldPause":{"Enabled":true},"AiTickThrottler":{"Enabled":false}}}}
                """);

        Class<?> options = Class.forName(OPTIONS);
        Method isMixinEnabled = options.getMethod("isMixinEnabled", String.class);
        require(!enabled(isMixinEnabled, "MixinMountPlugin"), "mixin lookup must be false before bootstrap");
        Method hasSelection = options.getMethod("hasMixinSelection");
        require(!(boolean) hasSelection.invoke(null), "selection must be absent before bootstrap");

        try (URLClassLoader isolated = new URLClassLoader(
                new URL[] {classLocation(options)}, ClassLoader.getPlatformClassLoader())) {
            Class<?> isolatedOptions = isolated.loadClass(OPTIONS);
            Method isolatedLookup = isolatedOptions.getMethod("isMixinEnabled", String.class);
            require(!enabled(isolatedLookup, "MixinMountPlugin"), "isolated mixin lookup must be false before bootstrap");

            Class<?> pluginType = Class.forName(PLUGIN);
            Object plugin = pluginType.getConstructor().newInstance();
            Method preApply = pluginType.getMethod("shouldApplyMixin", String.class, String.class);
            require(!applies(plugin, preApply, "MixinMountPlugin"), "uninitialized plugin must select no mixins");
            pluginType.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
            Method shouldApply = pluginType.getMethod("shouldApplyMixin", String.class, String.class);

            require(applies(plugin, shouldApply, "MixinStoreShutdown"), "the shutdown timeout switch must select its store mixin");
            require(applies(plugin, shouldApply, "MixinLiveConfigModule"), "the live config switch must select its mixin");
            require(applies(plugin, shouldApply, "MixinWorldPathfindingBudget"), "an enabled experimental switch must select its mixin");
            require(applies(plugin, shouldApply, "MixinWorldPauseOwner"), "an enabled runtime feature must select its accessor");
            require(!applies(plugin, shouldApply, "MixinThrottleFreezeSave"), "a disabled runtime feature must not select its accessor");
            require(applies(plugin, shouldApply, "MixinChunkGridAccess"), "shared storage access must be independent of instance creation");
            require(enabled(isMixinEnabled, "MixinMountPlugin"), "bootstrap must publish selected mixins before lazy targets load");
            require((boolean) hasSelection.invoke(null), "successful bootstrap must publish a selection");
            require(!enabled(isMixinEnabled, null), "null mixin lookup must be false");
            require(!enabled(isMixinEnabled, "MixinNotConfigured"), "unknown mixin lookup must be false");
            require(!applies(plugin, shouldApply, "MixinNotConfigured"), "unknown mixins must never apply");
            require(enabled(isMixinEnabled, "MixinWorldPauseOwner"), "bootstrap must publish dependency mixins");
            require(!enabled(isMixinEnabled, "MixinPlayerChunkTrackerSystems"), "disabled mixins must not be published as active");
            require(enabled(isolatedLookup, "MixinMountPlugin"), "selected mixins must cross the early/main classloader boundary");
            require(!enabled(isolatedLookup, "MixinPlayerChunkTrackerSystems"), "isolated lookup must preserve disabled mixin state");

            require(Files.readString(config).equals(original), "a start that changes nothing must leave the file as written");
        }
    }

    private static void verifyMalformedConfig(Path config) throws Exception {
        String malformed = "{\"Mixins\": [}";
        Files.writeString(config, malformed, StandardCharsets.UTF_8);
        Class<?> pluginType = Class.forName(PLUGIN);
        Object plugin = pluginType.getConstructor().newInstance();
        Throwable failure = null;
        try {
            pluginType.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
        } catch (InvocationTargetException wrapped) {
            failure = wrapped.getCause();
        }
        require(failure instanceof Error && failure.getClass().getSimpleName().equals("MixinInitialisationError"),
                "malformed config must stop startup instead of being swallowed by Mixin");
        require(failure.getMessage().contains(CONFIG), "malformed config error must identify the config path");
        require(failure.getMessage().toLowerCase().contains("malformed"), "malformed config error must explain the failure");
        require(Files.readString(config).equals(malformed), "malformed config must not be replaced");
        require(!(boolean) Class.forName(OPTIONS).getMethod("hasMixinSelection").invoke(null), "malformed config must publish no selection");
    }

    private static void verifyMissingConfig(Path config) throws Exception {
        Class<?> pluginType = Class.forName(PLUGIN);
        Object plugin = pluginType.getConstructor().newInstance();
        pluginType.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
        require(!Files.exists(config), "a missing config has nothing to store and must not be written");
        require(!Files.exists(config.resolveSibling("config.json")), "early bootstrap must not create native runtime config");
    }

    private static void verifyMapping() throws Exception {
        var field = Class.forName(PLUGIN).getDeclaredField("ALL_MIXINS");
        field.setAccessible(true);
        Set<?> mapped = (Set<?>) field.get(null);
        try (var input = PolicyMixinConfigRegression.class.getResourceAsStream("/refixes.mixins.json")) {
            require(input != null, "mixin manifest must be on the regression classpath");
            var array = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("mixins");
            Set<String> listed = new HashSet<>();
            array.forEach(value -> require(listed.add(value.getAsString()), "duplicate manifest mixin " + value));
            require(mapped.equals(listed), "every listed mixin must have exactly one policy mapping: mapped=" + mapped + " listed=" + listed);
        }
        var toggles = Class.forName(PLUGIN).getDeclaredField("TOGGLES");
        toggles.setAccessible(true);
        Set<String> onByDefault = new HashSet<>();
        for (Object toggle : (List<?>) toggles.get(null)) {
            Method jsonPath = toggle.getClass().getDeclaredMethod("jsonPath");
            Method enabled = toggle.getClass().getDeclaredMethod("defaultEnabled");
            jsonPath.setAccessible(true);
            enabled.setAccessible(true);
            String[] parts = (String[]) jsonPath.invoke(toggle);
            if ((boolean) enabled.invoke(toggle)) onByDefault.add(String.join(".", parts));
        }
        for (String backport : List.of("FluidDrain", "ChangeStatTarget", "AnimationWaitSpeed", "StateAliasOrder"))
            require(!onByDefault.contains("Mixins.Correctness." + backport),
                    "the gameplay backport " + backport + " must be off by default");
    }

    private static void verifyExplicitSelection(Path config) throws Exception {
        Files.writeString(config, """
                {"Mixins": {
                  "Correctness": {"WorldTransfer": false, "MountPlugin": false, "TrackedPlacementOnAddRemove": false,
                                  "ChunkSaveConcurrency": false},
                  "Compatibility": {"ServerAuthManager": false},
                  "Optimizations": {"CodecMetadata": false},
                  "Tuning": {"PathfindingLimits": true},
                  "Features": {"SharedInstances": true},
                  "Recovery": {"ShutdownSaveTimeout": true},
                  "Experimental": {"PathfindingBudget": true}
                }}
                """);
        String runtimeConfig = """
                {"Runtime": {"Tuning": {
                  "IdleWorldPause": {"Enabled": true},
                  "AiTickThrottler": {"Enabled": true}
                }}}
                """;
        Files.writeString(config.resolveSibling("config.json"), runtimeConfig);
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        type.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        for (String mixin : Set.of("MixinBodyMotionFindBase", "MixinWorldPathfindingBudget", "MixinAStarLimits",
                "MixinStoreShutdown", "MixinInstancesPlugin", "MixinBlockSectionSaveMarks",
                "MixinWorldPauseOwner", "MixinThrottleFreezeSave")) {
            require(applies(plugin, apply, mixin), "explicit toggle must select " + mixin);
        }
        for (String mixin : Set.of("MixinWorldTransfer", "MixinCodecMetadata", "MixinRandomTickSaveScope",
                "MixinServerAuthManager", "MixinOptions", "MixinMountPlugin", "MixinTrackedPlacementOnAddRemove")) {
            require(!applies(plugin, apply, mixin), "independent disabled toggle must leave out " + mixin);
        }
        var saved = JsonParser.parseString(Files.readString(config)).getAsJsonObject().getAsJsonObject("Mixins");
        require(Files.readString(config.resolveSibling("config.json")).equals(runtimeConfig), "early bootstrap must not rewrite native runtime config");
        require(saved.getAsJsonObject("Experimental").get("PathfindingBudget").getAsBoolean(), "pathfinding budget intent must survive serialization");
        require(!saved.getAsJsonObject("Correctness").get("MountPlugin").getAsBoolean(), "explicit false intent must survive serialization");
    }

    private static void verifyAdaptiveStreaming(Path config) throws Exception {
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        Method load = type.getMethod("onLoad", String.class);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        var adaptive = List.of("MixinAdaptiveTracker", "MixinAdaptiveWorld", "MixinAdaptivePing");
        load.invoke(plugin, MIXIN_PACKAGE);
        for (String mixin : adaptive)
            require(!applies(plugin, apply, mixin), "adaptive streaming must be off by default: " + mixin);

        Files.writeString(config, """
                {"Mixins":{"Tuning":{"AdaptiveChunkStreaming":true}}}
                """);
        load.invoke(plugin, MIXIN_PACKAGE);
        for (String mixin : adaptive)
            require(applies(plugin, apply, mixin), "adaptive streaming must select " + mixin);
        require(!applies(plugin, apply, "MixinPlayerChunkTrackerSystems"), "adaptive streaming selected fixed limits");
        require(EarlyOptions.adaptiveBounds() == null, "adaptive streaming must wait for runtime settings");
        EarlyOptions.ADAPTIVE_MIN_SECTIONS_PER_SECOND.setSupplier(() -> 600);
        EarlyOptions.setAvailable(true);
        require(EarlyOptions.adaptiveBounds() == null, "an inverted rate range must not activate default limits");
        EarlyOptions.ADAPTIVE_INITIAL_SECTIONS_PER_SECOND.setSupplier(() -> 700);
        EarlyOptions.setAvailable(true);
        var bounds = EarlyOptions.adaptiveBounds();
        require(bounds != null && bounds.minimum() == 600 && bounds.start() == 700,
                "valid custom rates must reach the adaptive controller");

        Files.writeString(config, """
                {"Mixins":{"Tuning":{"AdaptiveChunkStreaming":true,"ChunkStreaming":true}}}
                """);
        load.invoke(plugin, MIXIN_PACKAGE);
        EarlyOptions.setAvailable(true);
        require(applies(plugin, apply, "MixinPlayerChunkTrackerSystems") && applies(plugin, apply, "MixinPlayerViewRadius"),
                "adaptive streaming must not displace either fixed hook");
        require(EarlyOptions.adaptiveBounds() == null, "fixed streaming must retain exclusive control of the limits");
    }

    private static void verifyMisplacedRuntime(Path config) throws Exception {
        Files.writeString(config, """
                {"Mixins":{"Correctness":{"WorldOwnership":false}},
                 "Runtime":{"Tuning":{
                  "IdleWorldPause":{"Enabled":true},
                  "AiTickThrottler":{"Enabled":true}
                }}}
                """);
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        type.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        for (String mixin : Set.of("MixinWorldPauseOwner", "MixinThrottleFreezeSave")) {
            require(!applies(plugin, apply, mixin), "misplaced runtime key must not activate " + mixin);
        }
    }

    private static void verifyReload(Path config) throws Exception {
        Class<?> type = Class.forName(PLUGIN);
        Class<?> options = Class.forName(OPTIONS);
        Object plugin = type.getConstructor().newInstance();
        Method load = type.getMethod("onLoad", String.class);
        Method lookup = options.getMethod("isMixinEnabled", String.class);
        try (URLClassLoader isolated = new URLClassLoader(new URL[] {classLocation(options)}, ClassLoader.getPlatformClassLoader())) {
            Method isolatedLookup = isolated.loadClass(OPTIONS).getMethod("isMixinEnabled", String.class);
            load.invoke(plugin, MIXIN_PACKAGE);
            require(enabled(lookup, "MixinMountPlugin") && enabled(isolatedLookup, "MixinMountPlugin"), "bootstrap selection must reach both classloaders");
            Files.writeString(config, "{\"Mixins\":{\"Correctness\":{\"MountPlugin\":false}}}");
            load.invoke(plugin, MIXIN_PACKAGE);
            require(!enabled(lookup, "MixinMountPlugin") && !enabled(isolatedLookup, "MixinMountPlugin"), "reloaded selection must invalidate both classloader caches");
            Files.writeString(config, "{");
            require(loadFailure(type, plugin) instanceof Error, "invalid reload must stop startup");
            require(!enabled(lookup, "MixinCodecMetadata") && !enabled(isolatedLookup, "MixinCodecMetadata"), "failed reload must clear selected mixins");
            require(!(boolean) options.getMethod("hasMixinSelection").invoke(null), "failed reload must clear the published selection");
        }
    }

    private static void verifyDependency(Path config, String original, String feature, String dependency, String mixin)
            throws Exception {
        Files.writeString(config, original);
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        String log = captured(() -> require(loadFailure(type, plugin) == null, "a switch without its dependency must not stop startup"));
        require(log.contains("[Refixes] " + feature + " is off on this start because it needs " + dependency + ", which is off."),
                "the switch that is turned off and the switch it needs must be named:\n" + log);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        require(!applies(plugin, apply, mixin), "a switch without its dependency must not apply " + mixin);
        require(applies(plugin, apply, "MixinMountPlugin"), "the other switches must still apply");
        require(Files.readString(config).equals(original), "the file must keep the owner's values, " + feature + " included");
        Class<?> options = Class.forName(OPTIONS);
        @SuppressWarnings("unchecked")
        List<String> skipped = (List<String>) options.getMethod("skippedSwitches").invoke(null);
        require(skipped.contains(feature), "a switch without its dependency must be listed as skipped: " + skipped);
        @SuppressWarnings("unchecked")
        List<String> changed = (List<String>) options.getMethod("changedSwitches").invoke(null);
        require(changed.contains(feature + "=false (needs " + dependency + ", which is off)")
                        && changed.stream().noneMatch(entry -> entry.equals(feature + "=true")),
                "a switch without its dependency must be reported as off in the settings rows: " + changed);
    }

    private static final String RETIRED_ONLY = "{\"Mixins\":{\"Optimizations\":{\"SkipEmptyLightSections\":true}}}";

    private static final String BACKPORTS_OFF = "{\"OtherServerVersions\":\"Never\",\"Mixins\":{\"Backports\":{"
            + "\"ShutdownRemoval\":false,\"ShutdownSaveFailure\":false,\"StaticLayers\":false,\"ModelParticleScale\":false}}}";

    private static void verifyBackportsKept(Path config, String reason) throws Exception {
        verifyVersionRejected(config, BACKPORTS_OFF, reason);
        String log = captured(() -> {
            Class<?> type = Class.forName(PLUGIN);
            require(loadFailure(type, type.getConstructor().newInstance()) == null, "second start must not fail");
        });
        for (String key : List.of("ShutdownRemoval", "ShutdownSaveFailure", "StaticLayers", "ModelParticleScale"))
            require(log.contains("Refixes.json: Ignored retired setting Mixins.Backports." + key + "=false (Hytale 0.8.0 has"
                            + " this fix itself, and Refixes no longer supports Hytale 0.7). The file is unchanged on this"
                            + " start"),
                    "a start with early patches off must name the removal of " + key + " again:\n" + log);
        require(Files.readString(config).equals(BACKPORTS_OFF), "a start with early patches off must keep the old keys");
    }

    private static void verifyTransferDependency(Path config) throws Exception {
        String original = "{\"Mixins\":{\"Correctness\":{\"StorageOrdering\":false}}}";
        Files.writeString(config, original);
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        require(loadFailure(type, plugin) == null, "StorageOrdering=false must not stop startup on Hytale 0.8");
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        require(applies(plugin, apply, "MixinWorldTransfer"), "WorldTransfer must apply without StorageOrdering on Hytale 0.8");
    }

    private static void verifyFailedWrite(Path config) throws Exception {
        Files.writeString(config, "{\"Mixins\":{\"Correctness\":{\"MountPlugin\":false},"
                + "\"Optimizations\":{\"SkipEmptyLightSections\":true}}}");
        Path parent = config.getParent();
        require(parent.toFile().setWritable(false), "could not make the config directory read-only");
        try {
            Class<?> type = Class.forName(PLUGIN);
            Object plugin = type.getConstructor().newInstance();
            require(loadFailure(type, plugin) == null, "failed config write must not stop startup");
            Method lookup = Class.forName(OPTIONS).getMethod("isMixinEnabled", String.class);
            require(enabled(lookup, "MixinWorldTransfer"),
                    "failed write must still publish the selection");
            require(!enabled(lookup, "MixinMountPlugin"), "failed write must keep the configured selection");
        } finally {
            parent.toFile().setWritable(true);
        }
    }

    private static void verifyAllDisabled(Path config) throws Exception {
        Class<?> type = Class.forName(PLUGIN);
        Class<?> options = Class.forName(OPTIONS);
        Object plugin = type.getConstructor().newInstance();
        Method load = type.getMethod("onLoad", String.class);
        load.invoke(plugin, MIXIN_PACKAGE);
        JsonObject root = new JsonObject();
        var paths = type.getDeclaredField("SWITCH_PATHS");
        paths.setAccessible(true);
        for (Object path : (Set<?>) paths.get(null)) {
            String[] parts = path.toString().split("\\.");
            JsonObject current = root;
            for (int i = 0; i < parts.length - 1; i++) {
                if (!current.has(parts[i])) current.add(parts[i], new JsonObject());
                current = current.getAsJsonObject(parts[i]);
            }
            current.addProperty(parts[parts.length - 1], false);
        }
        Files.writeString(config, root.toString());
        load.invoke(plugin, MIXIN_PACKAGE);
        require((boolean) options.getMethod("hasMixinSelection").invoke(null), "explicit all-disabled selection must still be published");
        var field = type.getDeclaredField("ALL_MIXINS");
        field.setAccessible(true);
        Method lookup = options.getMethod("isMixinEnabled", String.class);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        for (Object mixin : (Set<?>) field.get(null)) {
            require(!enabled(lookup, (String) mixin) && !applies(plugin, apply, (String) mixin), "all-disabled selection must leave out " + mixin);
        }
    }

    private static void verifyVersionAccepted(Path config) throws Exception {
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        String log = captured(() -> require(loadFailure(type, plugin) == null, "supported version must not stop startup"));
        require(!log.contains("Early mixins disabled") && !log.contains("Version gate overridden"),
                "supported version must pass the gate without rejection or override:\n" + log);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        require(applies(plugin, apply, "MixinWorldTransfer"), "supported version must apply the configured selection");
        require(!Files.exists(config), "a start without settings must not write the config");
        requireGenerator(plugin, apply, GeneratorState.OFF);
        Files.writeString(config, """
                {"Mixins":{"Optimizations":{"GeneratorBufferCapacity":true}}}
                """);
        type.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
        requireGenerator(plugin, apply, GeneratorState.ENABLED);
    }

    private enum GeneratorState { OFF, ENABLED, SKIPPED }

    private static void requireGenerator(Object plugin, Method apply, GeneratorState expected) throws Exception {
        String mixin = "MixinGeneratorBufferCapacity";
        boolean selected = expected == GeneratorState.ENABLED;
        require(EarlyOptions.isMixinEnabled(mixin) == selected && applies(plugin, apply, mixin) == selected,
                "expected generator buffer sizing to be " + expected + " on " + serverVersion());
        require(EarlyOptions.skippedSwitches().contains("Mixins.Optimizations.GeneratorBufferCapacity")
                        == (expected == GeneratorState.SKIPPED),
                "wrong generator skip state on " + serverVersion() + ": " + EarlyOptions.skippedSwitches());
    }

    private static void verifyIncompatibleGenerator(Path config) throws Exception {
        Files.writeString(config, GENERATOR_ALL);
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        type.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        requireGenerator(plugin, apply, GeneratorState.SKIPPED);
        require(applies(plugin, apply, "MixinMountPlugin"), "an incompatible generator must not disable unrelated patches");
        require(Files.readString(config).equals(GENERATOR_ALL), "an incompatible generator must preserve the opt-in");
    }

    private static void verifyVersionRejected(Path config, String original, String reason) throws Exception {
        String version = serverVersion();
        Files.writeString(config, original);
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        String log = captured(() -> require(loadFailure(type, plugin) == null, "unsupported version must not stop startup"));
        require(log.contains(reason), "rejection must give its reason \"" + reason + "\":\n" + log);
        require(log.contains("Early mixins disabled for Hytale " + version), "rejection must name the server version:\n" + log);
        require((boolean) Class.forName(OPTIONS).getMethod("hasMixinSelection").invoke(null), "rejection must publish an empty selection");
        Method lookup = Class.forName(OPTIONS).getMethod("isMixinEnabled", String.class);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        for (String mixin : allMixins()) {
            require(!enabled(lookup, mixin) && !applies(plugin, apply, mixin), "unsupported version must leave out " + mixin);
        }
        require(Files.readString(config).equals(original), "unsupported version must not write the config");
    }

    private static void verifyVersionUnchangedUnavailable(Path config, String otherServerVersions) throws Exception {
        if (otherServerVersions != null)
            Files.writeString(config, "{\"OtherServerVersions\":\"" + otherServerVersions + "\"}");
        String version = serverVersion();
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        String log = captured(() -> require(loadFailure(type, plugin) == null, "a failed comparison must not stop startup"));
        require(log.contains("Could not compare the Hytale " + version + " code"), "failed comparison must be reported:\n" + log);
        require(log.contains("Early mixins disabled for Hytale " + version), "failed comparison must disable early mixins:\n" + log);
        Method lookup = Class.forName(OPTIONS).getMethod("isMixinEnabled", String.class);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        for (String mixin : allMixins()) {
            require(!enabled(lookup, mixin) && !applies(plugin, apply, mixin), "failed comparison must leave out " + mixin);
        }
        if (otherServerVersions == null) require(!Files.exists(config), "failed comparison must not write the config");
    }

    private static void verifyVersionUnchangedApplied(Path config) throws Exception {
        Files.writeString(config, """
                {"OtherServerVersions":"AllNewerVersions","Mixins":{"Optimizations":{"GeneratorBufferCapacity":true}}}
                """);
        Map<String, Object> check = new HashMap<>();
        check.put("jar", "refixes.jar");
        check.put("pluginId", "IroriPowered:Refixes");
        check.put("status", "compared");
        check.put("usedMembers", "checked");
        check.put("baseline", HytaleLine.V09.target());
        check.put("detail", null);
        LoaderDiagnostics.WRITER.setChangedTargets(List.of(), List.of(check));
        String version = serverVersion();
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        String log = captured(() -> require(loadFailure(type, plugin) == null, "an unchanged newer version must not stop startup"));
        require(!log.contains("Early mixins disabled") && !log.contains("cannot compare"),
                "AllNewerVersions must not reject Hytale " + version + ":\n" + log);
        require(log.contains("Hytale " + version + " is newer than " + HytaleLine.V09.target()) && log.contains("whose Hytale code is unchanged"),
                "AllNewerVersions on Hytale " + version + " must apply the unchanged patches:\n" + log);
        Method lookup = Class.forName(OPTIONS).getMethod("isMixinEnabled", String.class);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        require(enabled(lookup, "MixinChunkTrackerQueryReentry") && applies(plugin, apply, "MixinChunkTrackerQueryReentry"),
                "AllNewerVersions on Hytale " + version + " must apply the unchanged MixinChunkTrackerQueryReentry");
        require(!applies(plugin, apply, "MixinChunkSaveQueueOrder"),
                "AllNewerVersions on Hytale " + version + " must leave out the world data switch ChunkSaveQueueOrder");
        requireGenerator(plugin, apply, GeneratorState.SKIPPED);
    }

    private static void verifyVersionOverride(Path config, String original, String logged) throws Exception {
        Files.writeString(config, original);
        Class<?> type = Class.forName(PLUGIN);
        Object plugin = type.getConstructor().newInstance();
        String log = captured(() -> require(loadFailure(type, plugin) == null, "override must not stop startup"));
        require(log.contains(logged), "override start must log " + logged + ":\n" + log);
        Method lookup = Class.forName(OPTIONS).getMethod("isMixinEnabled", String.class);
        Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
        require(enabled(lookup, "MixinStoreShutdown") && applies(plugin, apply, "MixinStoreShutdown"),
                "override must apply configured MixinStoreShutdown");
        JsonObject saved = JsonParser.parseString(Files.readString(config)).getAsJsonObject();
        require(saved.get("OtherServerVersions").getAsString().equals("AllPatches"),
                "override value must survive serialization: " + saved);
        require(saved.getAsJsonObject("Mixins").getAsJsonObject("Recovery").get("ShutdownSaveTimeout").getAsBoolean(),
                "toggle intent must survive serialization");
        requireGenerator(plugin, apply, GeneratorState.ENABLED);
        saved.getAsJsonObject("Mixins").getAsJsonObject("Optimizations").addProperty("GeneratorBufferCapacity", false);
        Files.writeString(config, saved.toString());
        type.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
        require(applies(plugin, apply, "MixinStoreShutdown"), "turning off generator sizing must keep the override active");
        requireGenerator(plugin, apply, GeneratorState.OFF);
    }

    private static void verifyVersionOverrideDependency(Path config) throws Exception {
        serverVersion();
        String original = "{\"OtherServerVersions\":\"AllPatches\",\"Mixins\":{\"Features\":{\"SharedInstances\":true,"
                + "\"SharedInstanceStorage\":false}}}";
        verifyDependency(config, original, "Mixins.Features.SharedInstances", "Mixins.Features.SharedInstanceStorage", "MixinInstancesPlugin");
    }

    private static String serverVersion() {
        String version = System.getProperty(SERVER_VERSION);
        require(version != null, "server version stub missing");
        return version;
    }

    private interface Action {
        void run() throws Exception;
    }

    private static String captured(Action action) throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(new OutputStream() {
            @Override
            public void write(int value) {
                buffer.write(value);
                original.write(value);
            }
        }, true, StandardCharsets.UTF_8));
        try {
            action.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static Set<String> allMixins() throws Exception {
        var field = Class.forName(PLUGIN).getDeclaredField("ALL_MIXINS");
        field.setAccessible(true);
        Set<String> mixins = new HashSet<>();
        for (Object mixin : (Set<?>) field.get(null)) mixins.add((String) mixin);
        return mixins;
    }

    private static Throwable loadFailure(Class<?> type, Object plugin) throws Exception {
        try {
            type.getMethod("onLoad", String.class).invoke(plugin, MIXIN_PACKAGE);
            return null;
        } catch (InvocationTargetException wrapped) {
            return wrapped.getCause();
        }
    }

    private static URL classLocation(Class<?> type) {
        return type.getProtectionDomain().getCodeSource().getLocation();
    }

    private static boolean enabled(Method lookup, String simpleName) throws Exception {
        return (boolean) lookup.invoke(null, simpleName);
    }

    private static boolean applies(Object plugin, Method shouldApply, String simpleName) throws Exception {
        return (boolean) shouldApply.invoke(plugin, "test.Target", MIXIN_PACKAGE + "." + simpleName);
    }
}
