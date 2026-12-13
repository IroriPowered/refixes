package cc.irori.refixes.util;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.version.HytaleLine;
import cc.irori.refixes.version.HytaleVersions;
import java.util.Arrays;
import java.util.stream.Collectors;

public final class ExactVersion {

    private ExactVersion() {}

    public static boolean applies() {
        return applies(versionGate(), HytaleVersions.running());
    }

    public static boolean overridable() {
        return overridable(versionGate(), HytaleVersions.running());
    }

    static boolean applies(String versionGate, String running) {
        return (versionGate != null && versionGate.startsWith("overridden:")) || HytaleLine.isTarget(running);
    }

    static boolean overridable(String versionGate, String running) {
        return versionGate != null
                && !versionGate.startsWith("hyinit:")
                && !versionGate.startsWith("hyinit-error:")
                && running != null
                && HytaleLine.nearest(running).covers(running);
    }

    public static String targets() {
        return Arrays.stream(HytaleLine.values()).map(HytaleLine::target).collect(Collectors.joining(" and "));
    }

    private static String versionGate() {
        return Early.isEnabled() && EarlyOptions.hasMixinSelection() ? EarlyOptions.versionGate() : null;
    }
}
