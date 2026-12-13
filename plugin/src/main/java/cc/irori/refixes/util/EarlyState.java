package cc.irori.refixes.util;

import cc.irori.refixes.early.EarlyOptions;
import java.util.List;

public final class EarlyState {

    private EarlyState() {}

    public static String describe() {
        if (!Early.isEnabled() || !EarlyOptions.hasMixinSelection()) {
            return "not loaded. Refixes is not running through Hyinit";
        }
        String gate = EarlyOptions.versionGate();
        String gateState = gate == null ? "" : gate.substring(0, Math.max(gate.indexOf(':'), 0));
        String gateVersion = gate == null ? "unknown" : gate.substring(gate.indexOf(':') + 1);
        if (gateState.equals("disabled")) {
            return "disabled by the version gate for Hytale " + gateVersion;
        }
        if (gateState.equals("hyinit-error")) {
            return "disabled because Hyinit's diagnostics API failed, see the startup log";
        }
        if (gateState.equals("hyinit")) {
            return "disabled because Hyinit " + gateVersion + " is older than " + EarlyOptions.REQUIRED_HYINIT;
        }
        String active = "active, " + EarlyOptions.enabledMixinCount() + " Mixin classes selected";
        if (gateState.equals("overridden")) {
            return active + ". Version gate overridden by OtherServerVersions=AllPatches for Hytale " + gateVersion;
        }
        if (gateState.equals("unchanged")) {
            List<String> skipped = EarlyOptions.skippedSwitches();
            return active + ". Hytale " + gateVersion + " is newer than the version this Refixes build was made for,"
                    + " only switches with unchanged Hytale code are applied, " + skipped.size() + " skipped"
                    + (skipped.isEmpty() ? "" : ": " + String.join(", ", skipped));
        }
        return active;
    }
}
