package cc.irori.refixes.early;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.hyinit.LoaderDiagnostics;
import cc.irori.refixes.version.HytaleLine;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;

public final class TargetFingerprintRegression {

    private static final Class<?> PLUGIN = RefixesMixinPlugin.class;
    private static final String FINGERPRINTS = "META-INF/hyinit/fingerprints.json";

    public static void main(String[] args) throws Exception {
        verifyBaselines();
        verifySwitches();
        verifyHyinitChanges();
        System.out.println("PASS unchanged code gate");
    }

    private static void verifyBaselines() throws Exception {
        @SuppressWarnings("unchecked")
        List<String> targets = (List<String>) field("TARGET_SERVER_VERSIONS").get(null);
        Path jar = Path.of(PLUGIN.getProtectionDomain().getCodeSource().getLocation().toURI());
        JsonObject servers;
        try (JarFile file = new JarFile(jar.toFile())) {
            require(file.getEntry(FINGERPRINTS) != null, "the Refixes JAR has no " + FINGERPRINTS);
            try (var reader = new InputStreamReader(file.getInputStream(file.getEntry(FINGERPRINTS)), StandardCharsets.UTF_8)) {
                servers = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("servers");
            }
        }
        require(servers.keySet().equals(Set.copyOf(targets)),
                "the Hyinit fingerprints must be recorded for exactly " + targets + ", found " + servers.keySet());
        for (String target : targets)
            require(!servers.getAsJsonObject(target).getAsJsonObject("mixins").isEmpty(),
                    "no Mixins in the Hyinit fingerprints for Hytale " + target);
    }

    private static void verifyHyinitChanges() throws Exception {
        String release = HytaleLine.V08.target();
        List<Map<String, Object>> targets = List.of(
                changedTarget("cc.irori.refixes.early.mixin.MixinWorldConfig", "method", "changed", release),
                changedTarget("cc.irori.refixes.early.mixin.MixinMountPlugin", "at", "missing", release),
                changedTarget("cc.irori.refixes.early.mixin.MixinMountPlugin", "call", "missing", null),
                changedTarget("cc.irori.refixes.early.mixin.MixinTickSleep", "method", "changed", release),
                changedTarget("other.plugin.mixin.MixinWorldConfig", "method", "changed", release));
        Map<String, List<String>> changes = hyinitChanges(targets, List.of(fingerprintCheck("compared", "checked", release)));
        require(changes.keySet().equals(Set.of("MixinWorldConfig", "MixinMountPlugin")),
                "Hyinit changed targets must map to the selected Refixes mixins only: " + changes);
        require(changes.get("MixinMountPlugin").equals(List.of(
                        "at com.hypixel.Target.member()V missing since Hytale " + release, "call com.hypixel.Target.member()V missing")),
                "a Hyinit changed target must name its kind, member, status and baseline: " + changes);
        require(hyinitChanges(List.of(), List.of(fingerprintCheck("compared", "checked", release + ".1"))).isEmpty(),
                "a comparison against a hotfix build of the target without changes must report none");
        List<List<Map<String, Object>>> refused = List.of(
                List.of(),
                List.of(fingerprintCheck("compared", "checked", "0.7.7")),
                List.of(fingerprintCheck("compared", "checked", "0.8.999999")),
                List.of(fingerprintCheck("compared", "checked", HytaleLine.V09.target())));
        for (List<Map<String, Object>> checks : refused) {
            try {
                hyinitChanges(List.of(), checks);
            } catch (IllegalStateException expected) {
                continue;
            }
            throw new AssertionError("a comparison Hyinit did not finish must not count as unchanged: " + checks);
        }
    }

    private static Map<String, List<String>> hyinitChanges(
            List<Map<String, Object>> targets, List<Map<String, Object>> checks) throws Exception {
        LoaderDiagnostics.WRITER.setChangedTargets(targets, checks);
        return RefixesMixinPlugin.hyinitChanges(
                "cc.irori.refixes.early.mixin.", Set.of("MixinWorldConfig", "MixinMountPlugin"));
    }

    private static Map<String, Object> fingerprintCheck(String status, String usedMembers, String baseline) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("jar", "refixes.jar");
        entry.put("pluginId", "IroriPowered:Refixes");
        entry.put("status", status);
        entry.put("usedMembers", usedMembers);
        entry.put("baseline", baseline);
        entry.put("detail", null);
        return entry;
    }

    private static Map<String, Object> changedTarget(String mixin, String kind, String status, String baseline) {
        Map<String, Object> target = new HashMap<>();
        target.put("jar", "refixes.jar");
        target.put("pluginId", "IroriPowered:Refixes");
        target.put("mixin", mixin);
        target.put("class", "com.hypixel.Target");
        target.put("member", "member()V");
        target.put("kind", kind);
        target.put("status", status);
        target.put("baseline", baseline);
        return target;
    }

    private static void verifySwitches() throws Exception {
        Method skipped = method("skippedSwitches", JsonObject.class, Set.class, Map.class, boolean.class);
        Method selection = method("selection", JsonObject.class, Set.class, Set.class, Set.class);
        Class<?> toggleType = Class.forName(PLUGIN.getName() + "$MixinToggle");
        Method path = method("path", toggleType);
        Method enabled = method("toggleEnabled", JsonObject.class, toggleType);
        Method toggleMixins = method("toggleMixins", toggleType, Set.class);
        Method toggle = method("toggle", String.class);
        List<?> toggles = (List<?>) field("TOGGLES").get(null);
        JsonObject config = new JsonObject();
        Set<?> noInterval = (Set<?>) selection.invoke(null, config, Set.of(), Set.of(), Set.of("MixinSavableSaveInterval"));
        require(noInterval.contains("MixinBlockSectionSaveMarks") && !noInterval.contains("MixinRandomTickSaveScope"),
                "unavailable save interval should suppress random tick scope, not block change marks");
        Map<?, ?> always = (Map<?, ?>) skipped.invoke(null, config, Set.of(), Map.of(), false);
        Set<String> defaultWorldData = new HashSet<>();
        Set<String> defaultDestructive = new HashSet<>();
        Method worldDataOf = toggleType.getDeclaredMethod("worldData");
        worldDataOf.setAccessible(true);
        for (Object entry : toggles) {
            Object worldData = worldDataOf.invoke(entry);
            if (worldData == null
                    || !(boolean) enabled.invoke(null, config, entry)
                    || ((Set<?>) toggleMixins.invoke(null, entry, Set.of())).isEmpty()) continue;
            String key = (String) path.invoke(null, entry);
            defaultWorldData.add(key);
            Method destructive = worldData.getClass().getDeclaredMethod("destructive");
            destructive.setAccessible(true);
            if ((boolean) destructive.invoke(worldData)) defaultDestructive.add(key);
        }
        require(always.keySet().equals(defaultWorldData),
                "on another minor version unchanged code must skip exactly the enabled world data switches: "
                        + always.keySet());

        Map<?, ?> partial = (Map<?, ?>) skipped.invoke(
                null, config, Set.of(), Map.of("MixinQuicConnectionAccess", List.of("changed")), false);
        require(extra(partial, always).equals(Set.of("Mixins.Correctness.QuicCloseRetention")),
                "one changed mixin must skip exactly its switch: " + partial);
        Set<?> selected = (Set<?>) selection.invoke(null, config, Set.of(), partial.keySet(), Set.of());
        for (String mixin : List.of("MixinQuicChannelClose", "MixinQuicConnectionAccess", "MixinQuicTimeoutAccess"))
            require(!selected.contains(mixin), "a skipped switch must leave out all of its mixins: " + mixin);
        require(selected.contains("MixinMountPlugin"), "an unchanged switch must stay applied");
        for (String mixin : List.of("MixinSaveCompletionWorld", "MixinChunkSaveQueueOrder", "MixinBlockSectionSaveMarks"))
            require(!selected.contains(mixin), "a world data switch must be left out: " + mixin);

        Map<?, ?> pacing =
                (Map<?, ?>) skipped.invoke(null, config, Set.of(), Map.of("MixinSetupConfigPacing", List.of("changed")), false);
        require(extra(pacing, always).equals(Set.of("Mixins.Correctness.OutgoingQueueLimits")),
                "changed setup pacing code must skip the queue limits as one switch: " + pacing);
        Set<?> unpaced = (Set<?>) selection.invoke(null, config, Set.of(), pacing.keySet(), Set.of());
        for (String mixin : List.of("MixinQuicheChannel", "MixinNettyChannelConnection", "MixinSetupAssetPacing"))
            require(!unpaced.contains(mixin), "queue limits must never apply without setup pacing: " + mixin);

        JsonObject windowOnly = JsonParser.parseString("""
                {"Mixins":{"Correctness":{"OutgoingQueueLimits":false},"Tuning":{"QuicInitialCongestionWindow":true}}}
                """).getAsJsonObject();
        Set<?> window = (Set<?>) selection.invoke(null, windowOnly, Set.of(), Set.of(), Set.of());
        require(window.contains("MixinQuicheListenerCongestionWindow") && window.contains("MixinQuicheNativeAccess")
                        && !window.contains("MixinQuicheChannel"),
                "the congestion window must be able to set the native config without enabling queue limits");
        Map<?, ?> nativeChange = (Map<?, ?>) skipped.invoke(null, windowOnly, Set.of(),
                Map.of("MixinQuicheNativeAccess", List.of("changed")), true);
        Set<?> withoutLookup = (Set<?>) selection.invoke(null, windowOnly, Set.of(), nativeChange.keySet(), Set.of());
        require(!withoutLookup.contains("MixinQuicheListenerCongestionWindow")
                        && !withoutLookup.contains("MixinQuicheNativeAccess"),
                "do not invoke an unavailable native config accessor on a newer server");

        Set<String> noRuntime = Set.of();
        Map<?, ?> base = (Map<?, ?>) skipped.invoke(null, config, noRuntime, Map.of(), false);
        require(base.containsKey("Mixins.Correctness.WorldOwnership"),
                "world ownership must be skipped on another version: " + base.keySet());
        selected = (Set<?>) selection.invoke(null, config, noRuntime, base.keySet(), Set.of());
        Set<Object> kept = new HashSet<>();
        for (Object entry : toggles) {
            if (!(boolean) enabled.invoke(null, config, entry) || base.containsKey(path.invoke(null, entry))) continue;
            Set<?> entryMixins = (Set<?>) toggleMixins.invoke(null, entry, noRuntime);
            require(selected.containsAll(entryMixins), "a kept switch must keep all of its mixins: " + path.invoke(null, entry));
            kept.addAll(entryMixins);
        }
        for (Object entry : toggles) {
            if (!base.containsKey(path.invoke(null, entry))) continue;
            for (Object mixin : (Set<?>) toggleMixins.invoke(null, entry, noRuntime)) {
                if (!kept.contains(mixin))
                    require(!selected.contains(mixin), "a mixin only skipped switches use must be left out: " + mixin);
            }
        }
        require(!selected.contains("MixinTickingThreadAccess"), "the accessor of skipped switches must be left out");

        Map<?, ?> shared = (Map<?, ?>)
                skipped.invoke(null, config, Set.of(), Map.of("MixinTickingThreadRunAccess", List.of("changed")), false);
        require(extra(shared, always).equals(Set.of("Mixins.Correctness.TickingThreadStart")),
                "a changed shared accessor must skip every switch that uses it: " + shared);
        selected = (Set<?>) selection.invoke(null, config, Set.of(), shared.keySet(), Set.of());
        require(!selected.contains("MixinTickingThreadRunAccess"), "a changed shared accessor must be left out");

        JsonObject recovery = new JsonObject();
        JsonObject switches = new JsonObject();
        JsonObject category = new JsonObject();
        category.addProperty("CorruptSectionReset", true);
        switches.add("Recovery", category);
        recovery.add("Mixins", switches);
        Map<?, ?> same = (Map<?, ?>) skipped.invoke(null, recovery, Set.of(), Map.of(), false);
        require(extra(same, always).equals(Set.of("Mixins.Recovery.CorruptSectionReset")),
                "an enabled Recovery switch must be skipped on another version even with unchanged code: " + same);

        Map<?, ?> sameMinor = (Map<?, ?>) skipped.invoke(null, config, noRuntime, Map.of(), true);
        require(extra(sameMinor, Map.of()).equals(defaultDestructive),
                "on the same minor version only destructive world data switches may be skipped: " + sameMinor);
        selected = (Set<?>) selection.invoke(null, config, noRuntime, sameMinor.keySet(), Set.of());
        for (String additive : defaultWorldData) {
            if (defaultDestructive.contains(additive)) continue;
            for (Object mixin : (Set<?>) toggleMixins.invoke(null, toggle.invoke(null, additive), noRuntime))
                require(selected.contains(mixin), "an unchanged additive world data switch must apply on the same minor"
                        + " version: " + additive + " " + mixin);
        }
        Map<?, ?> sameMinorChanged = (Map<?, ?>)
                skipped.invoke(null, config, Set.of(), Map.of("MixinChunkSaveQueueOrder", List.of("changed")), true);
        require(sameMinorChanged.keySet().equals(union(defaultDestructive, "Mixins.Correctness.ChunkSaveQueueOrder")),
                "on the same minor version an additive world data switch with changed code must be skipped: "
                        + sameMinorChanged);
        Map<?, ?> sameMinorRecovery = (Map<?, ?>) skipped.invoke(null, recovery, Set.of(), Map.of(), true);
        require(sameMinorRecovery.keySet().equals(union(defaultDestructive, "Mixins.Recovery.CorruptSectionReset")),
                "Recovery switches stay target-only on the same minor version: " + sameMinorRecovery);
        JsonObject targetOnly = JsonParser.parseString("""
                {"Mixins":{"Optimizations":{"FlockSensorGate":true,"GeneratorBufferCapacity":true,"SectionSerializationScratch":true}}}
                """).getAsJsonObject();
        for (boolean sameLine : new boolean[] {false, true}) {
            Map<?, ?> other = (Map<?, ?>) skipped.invoke(null, targetOnly, noRuntime, Map.of(), sameLine);
            require(other.containsKey("Mixins.Optimizations.FlockSensorGate"),
                    "native flock filter and range assumptions require a built-for version");
            require(other.containsKey("Mixins.Optimizations.GeneratorBufferCapacity"),
                    "unchanged generator code must not opt another version into buffer sizing");
            require(other.containsKey("Mixins.Optimizations.SectionSerializationScratch"),
                    "section scratch must not transform an unrecognized serializer");
            selected = (Set<?>) selection.invoke(null, targetOnly, noRuntime, other.keySet(), Set.of());
            require(!selected.contains("MixinGeneratorBufferCapacity"),
                    "a skipped generator switch must leave native buffer sizing in place");
        }
    }

    private static Set<String> union(Set<String> set, String element) {
        Set<String> union = new HashSet<>(set);
        union.add(element);
        return union;
    }

    private static Method method(String name, Class<?>... types) throws NoSuchMethodException {
        Method method = PLUGIN.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method;
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field field = PLUGIN.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Set<Object> extra(Map<?, ?> skipped, Map<?, ?> baseline) {
        Set<Object> extra = new HashSet<>(skipped.keySet());
        extra.removeAll(baseline.keySet());
        return extra;
    }
}
