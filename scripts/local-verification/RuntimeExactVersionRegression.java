package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.hyinit.shared.HyinitDiagnostics;
import cc.irori.refixes.version.HytaleLine;
import java.lang.reflect.Method;
import java.util.List;

public final class RuntimeExactVersionRegression {

    private record Row(String version, boolean builtFor, boolean overridable) {}
    private static final String RELEASE = HytaleLine.V08.target();
    private static final String PRE = HytaleLine.V09.target();

    private static final List<Row> ROWS = List.of(
            new Row("0.7.7", false, false),
            new Row("0.8.0-pre.8", false, true),
            new Row(RELEASE, true, true),
            new Row(RELEASE + ".1", false, false),
            new Row("0.8.999999", false, true),
            new Row(PRE.substring(0, PRE.indexOf("-pre.")) + "-pre.0", false, true),
            new Row(PRE, true, true),
            new Row(PRE + ".1", true, true),
            new Row("0.9.0-pre.999999", false, true),
            new Row("0.9.0", false, true),
            new Row("unknown", false, false),
            new Row(null, false, false));

    public static void main(String[] args) throws Exception {
        Class<?> type = Class.forName("cc.irori.refixes.util.ExactVersion");
        Method applies = type.getDeclaredMethod("applies", String.class, String.class);
        Method overridable = type.getDeclaredMethod("overridable", String.class, String.class);
        Method gate = Class.forName("cc.irori.refixes.early.RefixesMixinPlugin")
                .getDeclaredMethod("gate", String.class, String.class);
        applies.setAccessible(true);
        overridable.setAccessible(true);
        gate.setAccessible(true);
        String launched = HyinitDiagnostics.hytaleVersion();
        try {
            for (Row row : ROWS) {
                HyinitLaunchState.launchedOn(row.version());
                verify(row, applies, overridable, gate);
                HyinitLaunchState.launchedOn(null);
                verify(row, applies, overridable, gate);
            }
        } finally {
            HyinitLaunchState.launchedOn(launched);
        }
        require(type.getDeclaredMethod("targets").invoke(null).equals(RELEASE + " and " + PRE), "targets");
        System.out.println("RuntimeExactVersionRegression passed");
    }

    private static void verify(Row row, Method applies, Method overridable, Method gate) throws Exception {
        String version = row.version();
        require(gate.invoke(null, version, "SameMinorVersion").toString().equals("ALL") == row.builtFor(),
                "the early gate must apply every patch exactly on the built-for versions: " + version);
        for (String state : new String[] {null, "passed:", "unchanged:", "disabled:", "hyinit:", "hyinit-error:"}) {
            String versionGate = state == null ? null : state + version;
            require((boolean) applies.invoke(null, versionGate, version) == row.builtFor(),
                    "data-rewriting runtime features on Hytale " + version + " with gate " + versionGate
                            + " must " + (row.builtFor() ? "" : "not ") + "run");
        }
        boolean overridden = gate.invoke(null, version, "AllPatches").toString().equals("OVERRIDDEN");
        require(overridden == (row.overridable() && !row.builtFor()),
                "AllPatches must override exactly the covered other versions: " + version);
        if (overridden)
            require((boolean) applies.invoke(null, "overridden:" + version, version),
                    "AllPatches must turn data-rewriting runtime features on for Hytale " + version);
        require((boolean) overridable.invoke(null, "disabled:" + version, version) == row.overridable(),
                "the AllPatches hint must be offered exactly where AllPatches can apply: " + version);
        require(!(boolean) overridable.invoke(null, null, version), "without Hyinit AllPatches cannot apply: " + version);
        require(!(boolean) overridable.invoke(null, "hyinit:0.4.0", version),
                "with an old Hyinit AllPatches cannot apply: " + version);
        require(!(boolean) overridable.invoke(null, "hyinit-error:" + version, version),
                "with a failing Hyinit AllPatches cannot apply: " + version);
    }
}