package cc.irori.refixes.config;

import cc.irori.refixes.config.impl.EarlyConfig;
import cc.irori.refixes.config.impl.RefixesConfig;
import cc.irori.refixes.listener.CrashRecoveryNotice;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.codec.CollectingExtraInfo;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.util.RawJsonReader;
import com.hypixel.hytale.logger.HytaleLogger;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class UnknownConfigKeys {
    private static final String CRASH_RECOVERY =
            "Hytale reloads a crashed world that has a CrashRecovery block in its config, and the default world"
                    + " through Defaults.CrashRecovery";

    public record Retired(String formerDefault, String reason) {}

    public static final Map<String, Retired> RETIRED = Map.of(
            "Runtime.Recovery.Watchdog.AutoRestartWorlds",
                    new Retired("false", "the watchdog's world restart is removed. " + CRASH_RECOVERY),
            "Runtime.Recovery.Watchdog.RestartSaveTimeoutMs",
                    new Retired("15000", "the watchdog's world restart is removed. " + CRASH_RECOVERY),
            "Runtime.Recovery.Watchdog.AutoRestartingWorldFilter",
                    new Retired("[]", "the watchdog's world restart is removed. " + CRASH_RECOVERY),
            "Early.CylinderVisibility",
                    new Retired(
                            "{\"HeightMultiplier\":2.0}",
                            "Mixins.Tuning.CylinderVisibility is removed, it patched a small part of entity tracking"
                                    + " with no measured gain on a stock server"));

    public record Snapshot(List<String> unknownKeys, JsonElement saved) {}

    public record Report(List<String> unknown, List<String> retired, List<String> restartFilter) {
        public boolean typo() {
            return !unknown.isEmpty();
        }

        public List<String> lines(boolean saved) {
            List<String> lines = new ArrayList<>();
            for (String key : unknown) lines.add("Ignored unknown setting that stays in the file: " + key);
            for (String change : retired)
                lines.add(saved ? "Removed " + change : "Ignored " + change + ". The file is unchanged on this start");
            return lines;
        }
    }

    public static Snapshot decode(Path path, BuilderCodec<?> codec) throws IOException {
        if (!Files.exists(path)) return new Snapshot(List.of(), null);
        String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        CollectingExtraInfo extraInfo = new CollectingExtraInfo();
        Object decoded = codec.decodeJson(RawJsonReader.fromJsonString(text), extraInfo);
        extraInfo.getValidationResults().logOrThrowValidatorExceptions(HytaleLogger.getLogger());
        List<String> unknownKeys = List.copyOf(extraInfo.getUnknownKeys());
        boolean customLimit = decoded instanceof RefixesConfig
                && !EarlyConfig.MAX_SECTIONS_PER_TICK
                        .defaultValue()
                        .equals(EarlyConfig.get().getValue(EarlyConfig.MAX_SECTIONS_PER_TICK));
        if (unknownKeys.isEmpty() && !customLimit) return new Snapshot(unknownKeys, null);
        JsonElement saved;
        try {
            saved = JsonParser.parseString(text);
        } catch (RuntimeException e) {
            saved = null;
        }
        if (customLimit
                && saved instanceof JsonObject root
                && root.get("Early") instanceof JsonObject early
                && early.has(EarlyConfig.MAX_SECTIONS_PER_TICK.name())
                && !early.has(EarlyConfig.MAX_SECTIONS_PER_TICK_CUBIC.name())) {
            EarlyConfig config = EarlyConfig.get();
            config.setValue(
                    EarlyConfig.MAX_SECTIONS_PER_TICK_CUBIC, config.getValue(EarlyConfig.MAX_SECTIONS_PER_TICK));
        }
        return new Snapshot(unknownKeys, saved);
    }

    public static Report report(Snapshot snapshot) {
        if (snapshot.unknownKeys().isEmpty()) return new Report(List.of(), List.of(), null);
        JsonElement saved = snapshot.saved();
        List<String> restartFilter = saved == null ? null : CrashRecoveryNotice.restartFilter(saved);
        List<String> unknown = new ArrayList<>();
        List<String> retired = new ArrayList<>();
        List<String> unchanged = new ArrayList<>();
        for (String key : snapshot.unknownKeys()) {
            Retired entry = RETIRED.get(key);
            if (entry == null) {
                unknown.add(key);
            } else if (atFormerDefault(saved, key)
                    || (restartFilter != null && key.startsWith(CrashRecoveryNotice.SECTION))) {
                unchanged.add(key);
            } else {
                retired.add("retired setting " + key + " (" + entry.reason() + ")");
            }
        }
        if (!unchanged.isEmpty())
            retired.add("retired settings: "
                    + String.join(", ", unchanged.stream().sorted().toList())
                    + ". They do nothing in this Refixes, see Removed settings in the docs for what replaces them");
        return new Report(List.copyOf(unknown), List.copyOf(retired), restartFilter);
    }

    private static boolean atFormerDefault(JsonElement root, String key) {
        JsonElement current = root;
        for (String part : key.split("\\.")) {
            if (!(current instanceof JsonObject object)) return false;
            current = object.get(part);
        }
        return current != null
                && current.equals(JsonParser.parseString(RETIRED.get(key).formerDefault()));
    }

    private UnknownConfigKeys() {}
}
