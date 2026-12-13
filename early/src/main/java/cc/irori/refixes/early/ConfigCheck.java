package cc.irori.refixes.early;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ConfigCheck {

    private static final String MIXINS = "Mixins";
    private static final List<String> OLD_SECTIONS = List.of("Crashfixes", "Helpers");
    private static final String NO_GAIN_NPC_TYPE =
            "it replaced one map lookup with three volatile reads and was measured at 0.8% CPU in a scenario stock"
                    + " Hytale never runs";
    private static final String NOT_HYTALES_FIX =
            "it kept a removed world's folder reserved until its thread ended, so a world thread that never ended"
                    + " blocked that world name until a restart. Hytale 0.8 waits for the world's shutdown instead";
    private static final String AUTO_RESTART_REMOVED =
            "it served the watchdog's world restart, which is removed. Hytale reloads a crashed world that has a"
                    + " CrashRecovery block in its config, and the default world through Defaults.CrashRecovery";
    private static final String VISIBILITY_NO_GAIN =
            "it patched only the visible entity collection, a small part of entity tracking, with no measured gain"
                    + " on a stock server, and Hytale 0.8.0-pre.8 replaced that code";
    private static final String CHUNK_UNLOAD_FIXED =
            "Hytale 0.8.0-pre.8 unloads the loaded sections of a column in /chunk unload itself";
    private static final String IN_HYTALE_08 =
            "Hytale 0.8.0 has this fix itself, and Refixes no longer supports Hytale 0.7";
    private static final String WORLD_EVENTS_REDESIGNED =
            "Hytale 0.8.0 saves world events in order itself, and Refixes no longer supports Hytale 0.7";
    private static final String WORLD_REMOVAL_REDESIGNED =
            "Hytale 0.8.0 keeps a world name reserved until the world has stopped, and Refixes no longer supports"
                    + " Hytale 0.7";
    private static final String LIGHT_NO_GAIN =
            "it gave no measured gain and raised lighting CPU on Hytale 0.8 and 0.9";
    private static final Map<String, Retired> RETIRED = retired();
    private static final String OLD_BACKPORTS = "Backports";
    private static final String MERGED_SECTION = "Correctness";
    private static final String MERGED_FROM = "SetupPacing";
    private static final String MERGED_INTO = "OutgoingQueueLimits";
    private static final String MERGED_REASON =
            " (setup pacing is now part of " + MIXINS + "." + MERGED_SECTION + "." + MERGED_INTO;

    private ConfigCheck() {}

    private record Retired(boolean defaultValue, String reason) {}

    record Change(String saved, String unsaved) {
        String line(boolean written) {
            return written ? saved : unsaved + ". The file is unchanged on this start";
        }
    }

    static Change defaults(int count) {
        return new Change(
                "Removed " + count + " settings that equal their defaults. The file now keeps only the switches you"
                        + " changed. The Patches page lists every switch",
                "Kept " + count + " settings that equal their defaults");
    }

    private static Change removed(String change) {
        return new Change("Removed " + change, "Ignored " + change);
    }

    private static Retired on(String reason) {
        return new Retired(true, reason);
    }

    private static Retired off(String reason) {
        return new Retired(false, reason);
    }

    private static Map<String, Retired> retired() {
        Map<String, Retired> retired = new LinkedHashMap<>();
        retired.put(
                "Optimizations.SkipEmptyLightSections", off("Hytale 0.8.0-pre.7 skips empty light sections itself"));
        retired.put("Optimizations.NPCComponentType", off(NO_GAIN_NPC_TYPE));
        retired.put("Correctness.WorldRetirement", off(NOT_HYTALES_FIX));
        retired.put("Tuning.CylinderVisibility", off(VISIBILITY_NO_GAIN));
        retired.put("Experimental.Parallel.CollectVisible", off(VISIBILITY_NO_GAIN));
        retired.put("Optimizations.LightNeutralBlocks", off(LIGHT_NO_GAIN));
        retired.put("Optimizations.SkipUnchangedLightSaves", off(LIGHT_NO_GAIN));
        retired.put("Compatibility.Watchdog", on(AUTO_RESTART_REMOVED));
        retired.put("Compatibility.ChunkLoader", on(CHUNK_UNLOAD_FIXED));
        retired.put("Optimizations.RocksDbCompression", off(IN_HYTALE_08));
        retired.put("Optimizations.SoundHeaderValidation", on(IN_HYTALE_08));
        retired.put("Tuning.WorldHeightBounds", off(IN_HYTALE_08));
        retired.put("Correctness.PacketAdapters", on(IN_HYTALE_08));
        retired.put("Correctness.RocksDbFlush", on(IN_HYTALE_08));
        retired.put("Correctness.WorldGenReload", on(IN_HYTALE_08));
        retired.put("Correctness.WorldMapPacing", on(IN_HYTALE_08));
        retired.put("Recovery.WorldMapTracker", off(IN_HYTALE_08));
        retired.put("Correctness.WorldMapCache", on(IN_HYTALE_08));
        retired.put("Correctness.WorldEventSaving", on(WORLD_EVENTS_REDESIGNED));
        retired.put("Correctness.WorldReopenGuard", on(WORLD_REMOVAL_REDESIGNED));
        retired.put("Correctness.EntityModule", on(IN_HYTALE_08));
        retired.put("Correctness.TeleportInstanceInteraction", on(IN_HYTALE_08));
        retired.put("Correctness.TickingThreadStop", on(IN_HYTALE_08));
        retired.put("Correctness.SerializableArchetype", on(IN_HYTALE_08));
        retired.put("Correctness.StoredFlockSaving", on(IN_HYTALE_08));
        retired.put("Correctness.FluidChangeSaving", on(IN_HYTALE_08));
        retired.put("Correctness.FluidRelightSection", on(IN_HYTALE_08));
        retired.put("Correctness.ServerConfigSaveChain", on(IN_HYTALE_08));
        retired.put("Correctness.TickingThreadAbandon", on(IN_HYTALE_08));
        retired.put("Correctness.WorldTaskQueueClose", on(IN_HYTALE_08));
        retired.put("Correctness.ServerShutdownWatchdog", on(IN_HYTALE_08));
        retired.put("Correctness.WorldMapTickingStop", on(IN_HYTALE_08));
        retired.put("Correctness.UniverseDeletedCleanup", on(IN_HYTALE_08));
        retired.put("Correctness.MountMovementTeleport", on(IN_HYTALE_08));
        retired.put("Correctness.CommonAssetHashCleanup", on(IN_HYTALE_08));
        retired.put("Correctness.ObjectiveEntityRemoval", on(IN_HYTALE_08));
        retired.put("Correctness.FluidDropSection", on(IN_HYTALE_08));
        retired.put("Correctness.SoundChannelEncoding", on(IN_HYTALE_08));
        retired.put("Correctness.MessageSelect", on(IN_HYTALE_08));
        retired.put("Correctness.ServerManagerShutdown", on(IN_HYTALE_08));
        retired.put("Correctness.EntitySectionLoad", on(IN_HYTALE_08));
        retired.put("Correctness.PrefabPasteLoaded", on(IN_HYTALE_08));
        retired.put("Correctness.MapMarkerLocking", on(IN_HYTALE_08));
        retired.put("Correctness.PortalDeviceWorldClose", on(IN_HYTALE_08));
        retired.put("Correctness.RocksDbColumnRemoval", on(IN_HYTALE_08));
        retired.put("Correctness.RocksDbScanBounds", on(IN_HYTALE_08));
        retired.put("Backports.ShutdownRemoval", on(IN_HYTALE_08));
        retired.put("Backports.ShutdownSaveFailure", on(IN_HYTALE_08));
        retired.put("Backports.StaticLayers", on(IN_HYTALE_08));
        retired.put("Backports.ModelParticleScale", on(IN_HYTALE_08));
        return Collections.unmodifiableMap(retired);
    }

    static List<String> check(JsonObject config, Set<String> switches, List<Change> changes) {
        String setting = RefixesMixinPlugin.OTHER_SERVER_VERSIONS;
        List<String> log = new ArrayList<>();
        JsonElement value = config.get(setting);
        if (value != null) {
            String accepted = otherServerVersions(value);
            if (accepted == null) {
                config.remove(setting);
                changes.add(invalid(setting, value));
            } else {
                config.addProperty(setting, accepted);
            }
        }
        JsonElement mixins = config.get(MIXINS);
        if (mixins != null && !mixins.isJsonObject()) {
            config.remove(MIXINS);
            changes.add(invalid(MIXINS, mixins));
        }
        List<String> unknown = new ArrayList<>();
        for (String key : config.keySet()) {
            if (!key.equals(setting) && !key.equals(MIXINS)) unknown.add(key);
        }
        boolean oldLayout = false;
        if (config.get(MIXINS) instanceof JsonObject sections) {
            oldLayout = OLD_SECTIONS.stream().anyMatch(sections::has);
            List<String> unchanged = new ArrayList<>();
            retire(sections, unchanged, changes);
            merge(sections, unchanged, changes);
            if (!unchanged.isEmpty()) changes.add(grouped(unchanged));
            collect(sections, MIXINS, switches, unknown, changes);
        }
        if (oldLayout) {
            log.add("This file is from a Refixes older than 0.6.0. Switches under their old names are not read and use"
                    + " their defaults. Start the server once with Refixes 0.6.1 to convert the file, or delete it");
            unknown.removeIf(key -> OLD_SECTIONS.stream().anyMatch(old -> key.startsWith(MIXINS + "." + old + ".")));
        }
        if (!unknown.isEmpty()) {
            log.add("Ignored unknown settings that stay in the file: " + String.join(", ", unknown));
        }
        return log;
    }

    static String duplicates(String json) {
        List<String> duplicates = new ArrayList<>();
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setStrictness(Strictness.LENIENT);
            duplicates(reader, "", duplicates);
        } catch (IOException | IllegalStateException failure) {
            return null;
        }
        if (duplicates.isEmpty()) return null;
        return "Used the last value of settings set more than once: " + String.join(", ", duplicates);
    }

    private static void duplicates(JsonReader reader, String path, List<String> duplicates) throws IOException {
        JsonToken token = reader.peek();
        if (token == JsonToken.BEGIN_OBJECT) {
            Set<String> seen = new HashSet<>();
            reader.beginObject();
            while (reader.hasNext()) {
                String name = reader.nextName();
                String child = path.isEmpty() ? name : path + "." + name;
                if (!seen.add(name) && !duplicates.contains(child)) duplicates.add(child);
                duplicates(reader, child, duplicates);
            }
            reader.endObject();
        } else if (token == JsonToken.BEGIN_ARRAY) {
            reader.beginArray();
            while (reader.hasNext()) duplicates(reader, path + "[]", duplicates);
            reader.endArray();
        } else {
            reader.skipValue();
        }
    }

    private static void retire(JsonObject sections, List<String> unchanged, List<Change> changes) {
        for (Map.Entry<String, Retired> retired : RETIRED.entrySet()) {
            String[] path = retired.getKey().split("\\.");
            JsonObject[] parents = new JsonObject[path.length];
            parents[0] = sections;
            for (int i = 1; i < path.length && parents[i - 1] != null; i++)
                parents[i] = parents[i - 1].get(path[i - 1]) instanceof JsonObject child ? child : null;
            JsonObject parent = parents[path.length - 1];
            if (parent == null) continue;
            JsonElement value = parent.remove(path[path.length - 1]);
            if (value == null) continue;
            for (int i = path.length - 1; i > 1 && parents[i].isEmpty(); i--) parents[i - 1].remove(path[i - 1]);
            String name = MIXINS + "." + retired.getKey();
            if (isBoolean(value) && value.getAsBoolean() == retired.getValue().defaultValue()) {
                unchanged.add(name);
            } else {
                changes.add(removed("retired setting " + name + "=" + value + " ("
                        + retired.getValue().reason() + ")"));
            }
        }
        if (sections.get(OLD_BACKPORTS) instanceof JsonObject backports && backports.isEmpty())
            sections.remove(OLD_BACKPORTS);
    }

    private static void merge(JsonObject sections, List<String> unchanged, List<Change> changes) {
        if (!(sections.get(MERGED_SECTION) instanceof JsonObject section)) return;
        JsonElement value = section.remove(MERGED_FROM);
        if (value == null) return;
        String name = MIXINS + "." + MERGED_SECTION + "." + MERGED_FROM;
        String removed = "setting " + name + "=" + value;
        JsonElement into = section.get(MERGED_INTO);
        boolean wasOff = isBoolean(value) && !value.getAsBoolean();
        boolean alreadyOff = into != null && isBoolean(into) && !into.getAsBoolean();
        if (wasOff && !alreadyOff) {
            section.addProperty(MERGED_INTO, false);
            changes.add(removed(removed + " and set " + MIXINS + "." + MERGED_SECTION + "." + MERGED_INTO + "=false"
                    + MERGED_REASON + ", which was off without it)"));
        } else if (isBoolean(value)) {
            unchanged.add(name);
        } else {
            changes.add(removed(removed + MERGED_REASON + ")"));
        }
    }

    private static Change grouped(List<String> names) {
        return removed("retired settings: "
                + String.join(", ", names.stream().sorted().toList())
                + ". They do nothing in this Refixes, see Removed settings in the docs for what replaces them");
    }

    private static void collect(
            JsonObject object, String path, Set<String> switches, List<String> unknown, List<Change> changes) {
        List<String> invalid = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String child = path + "." + entry.getKey();
            JsonElement value = entry.getValue();
            boolean section = switches.stream().anyMatch(known -> known.startsWith(child + "."));
            if (switches.contains(child) ? !isBoolean(value) : section && !value.isJsonObject()) {
                invalid.add(entry.getKey());
                changes.add(invalid(child, value));
            } else if (section) {
                collect(value.getAsJsonObject(), child, switches, unknown, changes);
            } else if (!switches.contains(child)) {
                leaves(value, child, unknown);
            }
        }
        invalid.forEach(object::remove);
    }

    private static void leaves(JsonElement value, String path, List<String> unknown) {
        if (!value.isJsonObject() || value.getAsJsonObject().isEmpty()) {
            unknown.add(path);
            return;
        }
        for (Map.Entry<String, JsonElement> entry : value.getAsJsonObject().entrySet())
            leaves(entry.getValue(), path + "." + entry.getKey(), unknown);
    }

    private static Change invalid(String path, JsonElement value) {
        return new Change(
                "Replaced invalid value " + path + "=" + value + " with the default",
                "Used the default for invalid value " + path + "=" + value);
    }

    private static String otherServerVersions(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return null;
        for (String accepted : RefixesMixinPlugin.OTHER_SERVER_VERSIONS_VALUES) {
            if (accepted.equalsIgnoreCase(value.getAsString().trim())) return accepted;
        }
        return null;
    }

    private static boolean isBoolean(JsonElement value) {
        return value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean();
    }
}
