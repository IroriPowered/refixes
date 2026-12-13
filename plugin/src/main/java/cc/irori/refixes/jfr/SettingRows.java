package cc.irori.refixes.jfr;

import cc.irori.refixes.config.impl.RefixesConfig;
import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.util.PatchCounters;
import cc.irori.refixes.util.Early;
import cc.irori.refixes.util.EarlyState;
import com.hypixel.hytale.common.util.java.ManifestUtil;
import java.util.ArrayList;
import java.util.List;

final class SettingRows {

    private SettingRows() {}

    static void emit(String refixesVersion) {
        commit("Refixes version", refixesVersion);
        commit("Hytale server version", serverVersion());
        commit("Early patches", EarlyState.describe());
        if (EarlyMetrics.active()) {
            commit("Patch counters", PatchCounters.ENABLED ? "on" : PatchCounters.OFF_MESSAGE);
        }
        if (Early.isEnabled()) {
            commitAll(EarlyOptions.changedSwitches());
        }
        List<String> changed = new ArrayList<>();
        RefixesConfig.get().collectChangedValues("", changed);
        commitAll(changed);
    }

    private static void commitAll(List<String> entries) {
        for (String entry : entries) {
            int split = entry.indexOf('=');
            if (split < 0) {
                commit(entry, "");
            } else {
                commit(entry.substring(0, split), entry.substring(split + 1));
            }
        }
    }

    private static void commit(String name, String value) {
        Recorder.setting(name, value);
    }

    private static String serverVersion() {
        try {
            String version = ManifestUtil.getImplementationVersion();
            return version == null ? "unknown" : version;
        } catch (Throwable t) {
            return "unknown";
        }
    }
}
