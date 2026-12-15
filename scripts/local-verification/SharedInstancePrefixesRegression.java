package cc.irori.refixes.config.impl;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.util.SharedInstancePrefixes;
import cc.irori.refixes.listener.SharedInstanceStartupReport;
import cc.irori.refixes.listener.SharedInstanceStartupReport.Line;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.util.BsonUtil;
import com.hypixel.hytale.server.core.util.Config;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public final class SharedInstancePrefixesRegression {
    private static final List<String> ASSETS = List.of(
            "Basic", "Forgotten_Temple", "Forgotten_Temple_Goblins", "Portals/Debug_Portals_Goblins_Encounters",
            "Portals/Portals_Goblins", "Portals/Portals_Hedera", "Regions/Zone1_Plains1", "The_Deepworks");

    public static void main(String[] args) throws Exception {
        rule(new String[0], new String[] {"Portals/"}, "Basic", "Forgotten_Temple", "Forgotten_Temple_Goblins",
                "Regions/Zone1_Plains1", "The_Deepworks");
        rule(new String[] {"The_Deepworks"}, new String[] {"Portals/"}, "The_Deepworks");
        rule(new String[] {"Portals/Portals_Goblins"}, new String[] {"Portals/"}, "Portals/Portals_Goblins");
        rule(new String[] {"Portals/"}, new String[] {"Portals/"});
        rule(new String[0], new String[] {""});
        rule(new String[] {"Portals/"}, new String[] {"Portals/Debug_"}, "Portals/Portals_Goblins", "Portals/Portals_Hedera");
        rule(new String[0], new String[0], ASSETS.toArray(String[]::new));
        rule(new String[] {""}, new String[] {"Portals/"}, "Basic", "Forgotten_Temple", "Forgotten_Temple_Goblins",
                "Regions/Zone1_Plains1", "The_Deepworks");
        rule(new String[] {"Portals/Portals_Goblins"}, new String[] {""}, "Portals/Portals_Goblins");
        rule(new String[] {""}, new String[] {""});
        rule(new String[] {"portals/"}, new String[0]);
        require(SharedInstancePrefixes.isShared("Portals/Portals_Goblins", new String[] {"Portals/", "Portals/Portals_Goblins"},
                new String[] {"Portals/Portals_"}), "The longest include must win over a shorter one");
        require(!SharedInstancePrefixes.isShared("Portals/Portals_Goblins", new String[] {"Portals/Portals_"},
                new String[] {"Portals/", "Portals/Portals_Goblins"}), "The longest exclude must count");
        rule(new String[] {null}, new String[] {"Portals/"}, "Basic", "Forgotten_Temple", "Forgotten_Temple_Goblins",
                "Regions/Zone1_Plains1", "The_Deepworks");
        rule(new String[] {"The_Deepworks", null}, new String[] {null}, "The_Deepworks");
        require(!SharedInstancePrefixes.isShared("Portals\\Portals_Goblins", new String[0], new String[] {"Portals/"}),
                "A Windows asset name with a backslash must match the Portals/ exclude");
        require(SharedInstancePrefixes.isShared("Portals\\Portals_Goblins", new String[] {"Portals/Portals_Goblins"},
                new String[] {"Portals/"}), "A Windows asset name with a backslash must match the longer include");
        require(!SharedInstancePrefixes.isShared("Portals\\Portals_Hedera", new String[] {"Portals/Portals_Goblins"},
                new String[] {"Portals/"}), "A backslash name outside the include must stay unshared");
        require(!SharedInstancePrefixes.isShared("Portals\\Portals_Goblins", new String[0], new String[] {"Portals\\"}),
                "A configured prefix with a backslash must match as the same prefix with a slash");
        require(!SharedInstancePrefixes.isShared("Portals/Portals_Goblins", new String[] {"Portals\\"}, new String[] {"Portals/"}),
                "A backslash include and a slash exclude of the same prefix must tie and exclude");

        require(Arrays.equals(EarlyOptions.SHARED_INSTANCES_EXCLUDED_PREFIXES.get(), new String[] {"Portals/"}),
                "Early default of ExcludedPrefixes must be [\"Portals/\"]");
        require(EarlyOptions.SHARED_INSTANCES_INCLUDED_PREFIXES.get().length == 0, "Early default of IncludedPrefixes must be []");

        report();
        config();
        System.out.println("SharedInstancePrefixesRegression passed");
    }

    private static void rule(String[] included, String[] excluded, String... shared) {
        Set<String> expected = Set.of(shared);
        for (String asset : ASSETS) {
            require(SharedInstancePrefixes.isShared(asset, included, excluded) == expected.contains(asset),
                    "IncludedPrefixes " + Arrays.toString(included) + " ExcludedPrefixes " + Arrays.toString(excluded)
                            + " must " + (expected.contains(asset) ? "" : "not ") + "share " + asset);
        }
    }

    private static void report() {
        Set<String> keyed = Set.of("Forgotten_Temple_Goblins");
        List<Line> lines = SharedInstanceStartupReport.lines(ASSETS, asset -> {
            require(!asset.startsWith("Portals/") || asset.equals("Portals/Portals_Goblins"),
                    "Excluded assets without saved worlds must not be loaded: " + asset);
            return keyed.contains(asset);
        }, new String[0], new String[] {"Portals/"},
                folder -> folder.equals("instance-shared-Portals-Portals_Goblins")
                        || folder.equals("instance-shared-Forgotten_Temple_Goblins"));
        expect(lines, false, "Shared instance assets: Basic, Forgotten_Temple, Regions/Zone1_Plains1, The_Deepworks");
        expect(lines, false, "Saved shared world instance-shared-Portals-Portals_Goblins of Portals/Portals_Goblins is kept but unused"
                + " by new spawns because the SharedInstances prefixes no longer share it");
        require(lines.size() == 2, "An asset with its own InstanceKey must be neither listed nor reported unused: " + lines);

        lines = SharedInstanceStartupReport.lines(ASSETS, keyed::contains, new String[] {"Basic", "Basic", null},
                new String[] {"Portals/", "Portals/", null, "Basic"}, folder -> false);
        expect(lines, false, "Shared instance assets: none");
        expect(lines, true, "Shared instance prefix \"Basic\" is in both IncludedPrefixes and ExcludedPrefixes, so it shares nothing");
        require(lines.size() == 2, "Duplicate and null entries must still give one report: " + lines);

        List<String> colliding = List.of("A/B", "A-B");
        lines = SharedInstanceStartupReport.lines(colliding, asset -> false, new String[0], new String[] {"A/"},
                folder -> folder.equals("instance-shared-A-B"));
        expect(lines, false, "Shared instance assets: A-B");
        require(lines.size() == 1, "A folder that a shared asset still uses must not be reported unused: " + lines);

        List<String> windows = List.of("Basic", "Portals\\Portals_Goblins", "Portals\\Portals_Hedera");
        lines = SharedInstanceStartupReport.lines(windows, asset -> false, new String[] {"Portals/Portals_Goblins"},
                new String[0], folder -> false);
        expect(lines, false, "Shared instance assets: Portals/Portals_Goblins");
        require(lines.size() == 1, "A backslash asset list must give no false typo WARN: " + lines);
        lines = SharedInstanceStartupReport.lines(windows, asset -> false, new String[0], new String[0],
                folder -> folder.equals("instance-shared-Portals-Portals_Goblins"));
        expect(lines, false, "Shared instance assets: Basic, Portals/Portals_Goblins, Portals/Portals_Hedera");
        require(lines.size() == 1, "Unexpected startup lines for a backslash asset list: " + lines);
        lines = SharedInstanceStartupReport.lines(windows, asset -> false, new String[] {"Portals\\"}, new String[] {"Portals/"},
                folder -> false);
        expect(lines, false, "Shared instance assets: none");
        expect(lines, true, "Shared instance prefix \"Portals/\" is in both IncludedPrefixes and ExcludedPrefixes, so it shares nothing");
        require(lines.size() == 2, "A backslash prefix must be reported as the same entry: " + lines);

        lines = SharedInstanceStartupReport.lines(ASSETS, keyed::contains, new String[] {"Portalz/", "The_Deepworks"},
                new String[] {"Portals/", "The_Deepworks"}, folder -> false);
        expect(lines, false, "Shared instance assets: none");
        expect(lines, true, "IncludedPrefixes entry \"Portalz/\" matches no installed instance asset");
        expect(lines, true, "Shared instance prefix \"The_Deepworks\" is in both IncludedPrefixes and ExcludedPrefixes,"
                + " so it shares nothing");
        require(lines.size() == 3, "Unexpected startup lines: " + lines);
    }

    private static void expect(List<Line> lines, boolean warning, String text) {
        require(lines.contains(new Line(warning, text)), "Missing " + (warning ? "WARN" : "INFO") + " line: " + text + "\nin " + lines);
    }

    private static void config() throws Exception {
        SharedInstanceConfig shared = SharedInstanceConfig.get();
        require(Arrays.equals(shared.getValue(SharedInstanceConfig.EXCLUDED_PREFIXES), new String[] {"Portals/"}),
                "Default ExcludedPrefixes must be [\"Portals/\"]");
        require(shared.getValue(SharedInstanceConfig.INCLUDED_PREFIXES).length == 0, "Default IncludedPrefixes must be []");

        JsonObject fresh = start(null);
        require(array(fresh, "ExcludedPrefixes").equals(strings("Portals/")), "A new config must get ExcludedPrefixes [\"Portals/\"]: " + fresh);
        require(array(fresh, "IncludedPrefixes").equals(strings()), "A new config must get IncludedPrefixes []: " + fresh);

        JsonObject saved = start("{\"Runtime\":{\"Features\":{\"SharedInstances\":{\"ExcludedPrefixes\":[],\"ResetOnEmpty\":false}}}}");
        require(array(saved, "ExcludedPrefixes").equals(strings()), "A saved ExcludedPrefixes [] must stay []: " + saved);
        require(array(saved, "IncludedPrefixes").equals(strings()), "A config without IncludedPrefixes must get []: " + saved);
        require(shared.getValue(SharedInstanceConfig.EXCLUDED_PREFIXES).length == 0, "A saved ExcludedPrefixes [] must be read as []");

        JsonObject missing = start("{\"Runtime\":{\"Features\":{\"SharedInstances\":{\"ResetOnEmpty\":true}}}}");
        require(array(missing, "ExcludedPrefixes").equals(strings("Portals/")),
                "A config without ExcludedPrefixes must get [\"Portals/\"]: " + missing);

        JsonObject both = start("{\"Runtime\":{\"Features\":{\"SharedInstances\":{\"IncludedPrefixes\":[\"Portals/Portals_Goblins\"],"
                + "\"ExcludedPrefixes\":[\"Portals/\",\"\"]}}}}");
        require(array(both, "IncludedPrefixes").equals(strings("Portals/Portals_Goblins")), "IncludedPrefixes was not kept: " + both);
        require(array(both, "ExcludedPrefixes").equals(strings("Portals/", "")), "ExcludedPrefixes was not kept: " + both);
    }

    private static JsonObject start(String content) throws Exception {
        Path directory = Files.createTempDirectory("refixes-shared-prefixes-");
        Path file = directory.resolve("config.json");
        if (content != null) Files.writeString(file, content);
        SharedInstanceConfig.get().setValue(SharedInstanceConfig.INCLUDED_PREFIXES, SharedInstanceConfig.INCLUDED_PREFIXES.defaultValue());
        SharedInstanceConfig.get().setValue(SharedInstanceConfig.EXCLUDED_PREFIXES, SharedInstanceConfig.EXCLUDED_PREFIXES.defaultValue());
        Config<RefixesConfig> config = new Config<>(directory, "config", RefixesConfig.get().getCodec());
        config.load().join();
        BsonUtil.writeDocument(file, RefixesConfig.get().getCodec().encode(config.get(), new ExtraInfo()))
                .join();
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("Runtime")
                .getAsJsonObject("Features").getAsJsonObject("SharedInstances");
    }

    private static JsonArray array(JsonObject section, String key) {
        return section.getAsJsonArray(key);
    }

    private static JsonArray strings(String... values) {
        JsonArray array = new JsonArray();
        for (String value : values) array.add(value);
        return array;
    }
}
