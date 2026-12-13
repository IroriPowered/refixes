package cc.irori.refixes.early;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.hyinit.shared.HyinitDiagnostics;
import cc.irori.refixes.version.HytaleLine;
import cc.irori.refixes.version.HytaleVersions;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import local.hyinit.verify.HyinitLaunchState;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

public final class VersionTableRegression {

    private static final String IF_HYTALE = "Lcc/irori/hyinit/api/IfHytale;";
    private static final HytaleLine V08 = HytaleLine.V08;
    private static final HytaleLine V09 = HytaleLine.V09;
    private static final String RELEASE = V08.target();
    private static final String PRE = V09.target();
    private static final String NEXT_RELEASE = "0.8.999999";
    private static final String NEXT_PRE = "0.9.0-pre.999999";

    private record Row(String version, HytaleLine set, HytaleLine nearest, RefixesMixinPlugin.Gate gate) {}

    private static final List<Row> DEFAULT = List.of(
            new Row("0.7.7", null, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row("0.8.0-pre.8", V08, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row(RELEASE, V08, V08, RefixesMixinPlugin.Gate.ALL),
            new Row(RELEASE + ".1", null, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row(NEXT_RELEASE, V08, V08, RefixesMixinPlugin.Gate.UNCHANGED),
            new Row("0.8.1-pre.1", null, V08, RefixesMixinPlugin.Gate.DISABLED),
            // A pre-release before the first shipped hotfix must not use a release fingerprint as proof of support.
            new Row(olderPre(), V09, V09, RefixesMixinPlugin.Gate.DISABLED),
            new Row(PRE, V09, V09, RefixesMixinPlugin.Gate.ALL),
            new Row(PRE + ".1", V09, V09, RefixesMixinPlugin.Gate.ALL),
            new Row(NEXT_PRE, V09, V09, RefixesMixinPlugin.Gate.UNCHANGED),
            new Row("0.9.0", V09, V09, RefixesMixinPlugin.Gate.UNCHANGED),
            new Row("0.9.1", V09, V09, RefixesMixinPlugin.Gate.UNCHANGED),
            new Row("0.9.0.1", null, V09, RefixesMixinPlugin.Gate.DISABLED),
            new Row("0.10.0-pre.1", V09, V09, RefixesMixinPlugin.Gate.DISABLED),
            new Row("unknown", null, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row(null, null, V08, RefixesMixinPlugin.Gate.DISABLED));

    private static final List<Row> ALL_PATCHES = List.of(
            new Row("0.7.7", null, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row("0.8.0-pre.8", V08, V08, RefixesMixinPlugin.Gate.OVERRIDDEN),
            new Row("0.8.0.1", null, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row("0.8.1-pre.1", null, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row(olderPre(), V09, V09, RefixesMixinPlugin.Gate.OVERRIDDEN),
            new Row(NEXT_PRE, V09, V09, RefixesMixinPlugin.Gate.OVERRIDDEN),
            new Row("0.9.0.1", null, V09, RefixesMixinPlugin.Gate.DISABLED),
            new Row("0.10.0-pre.1", V09, V09, RefixesMixinPlugin.Gate.OVERRIDDEN),
            new Row("unknown", null, V08, RefixesMixinPlugin.Gate.DISABLED));

    private static final List<Row> ALL_NEWER = List.of(
            new Row("0.9.0", V09, V09, RefixesMixinPlugin.Gate.UNCHANGED),
            new Row(NEXT_PRE + ".2", V09, V09, RefixesMixinPlugin.Gate.UNCHANGED),
            new Row("0.8.1-pre.1", null, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row("0.10.0-pre.1", V09, V09, RefixesMixinPlugin.Gate.UNCHANGED),
            new Row("0.9.0.1", null, V09, RefixesMixinPlugin.Gate.DISABLED),
            new Row("0.8.0-pre.8", V08, V08, RefixesMixinPlugin.Gate.DISABLED));

    private static final List<Row> NEVER = List.of(
            new Row(RELEASE, V08, V08, RefixesMixinPlugin.Gate.ALL),
            new Row(NEXT_RELEASE, V08, V08, RefixesMixinPlugin.Gate.DISABLED),
            new Row(NEXT_PRE, V09, V09, RefixesMixinPlugin.Gate.DISABLED));

    public static void main(String[] args) throws Exception {
        Set<String> ranges = ranges();
        require(ranges.equals(Set.of("<0.9.0-0")),
                "every @IfHytale in the Refixes JAR must name the release line below the pre-release, found " + ranges);
        verify(DEFAULT, RefixesMixinPlugin.SAME_MINOR_VERSION);
        verify(ALL_PATCHES, RefixesMixinPlugin.ALL_PATCHES);
        verify(ALL_NEWER, RefixesMixinPlugin.ALL_NEWER_VERSIONS);
        verify(NEVER, RefixesMixinPlugin.NEVER);
        order("0.8.0", HytaleLine.Relation.TARGET, "0.8.0", "0.8.0.1");
        order("0.8.0", HytaleLine.Relation.OLDER, "0.8.0-pre.8", "0.8.0-pre.1", "0.7.7", "0.6.0-pre.13.1");
        order("0.8.0", HytaleLine.Relation.NEWER_SAME_MINOR, "0.8.1", "0.8.1-pre.1", "0.8.70");
        order("0.8.0", HytaleLine.Relation.NEWER_MINOR, "0.9.0-pre.1", "0.9.0", "1.0.0");
        order("0.9.0-pre.1.1", HytaleLine.Relation.TARGET, "0.9.0-pre.1.1", "0.9.0-pre.1.2");
        order("0.9.0-pre.1.1", HytaleLine.Relation.OLDER, "0.8.0", "0.9.0-pre.0", "0.9.0-pre.1");
        order("0.9.0-pre.1.1", HytaleLine.Relation.NEWER_SAME_MINOR, "0.9.0-pre.2", "0.9.0", "0.9.1");
        order("0.9.0-pre.1.1", HytaleLine.Relation.NEWER_MINOR, "0.10.0-pre.1", "1.0.0");
        order("0.8.0", HytaleLine.Relation.UNKNOWN, null, "unknown", "0.8", "0.8.1-beta", "0.8.99999999999", " 0.8.0");
        require(HytaleLine.minor("0.9.0-pre.1").equals("0.9"), "the minor version of 0.9.0-pre.1 is 0.9");
        System.out.println("PASS Hytale version table");
    }

    private static void verify(List<Row> rows, String otherServerVersions) throws Exception {
        String launched = HyinitDiagnostics.hytaleVersion();
        try {
            for (Row row : rows) {
                HyinitLaunchState.launchedOn(row.version());
                verify(row, otherServerVersions, "Hyinit");
                HyinitLaunchState.launchedOn(null);
                verify(row, otherServerVersions, "Hytale's rule");
            }
        } finally {
            HyinitLaunchState.launchedOn(launched);
        }
    }

    private static void verify(Row row, String otherServerVersions, String matcher) throws Exception {
        String label = row.version() + " with " + otherServerVersions + " under " + matcher;
        HytaleLine set = null;
        for (HytaleLine line : HytaleLine.values()) {
            if (!line.covers(row.version())) continue;
            require(set == null, label + ": matches both @IfHytale sets");
            set = line;
        }
        require(set == row.set(), label + ": set " + set + ", expected " + row.set());
        HytaleLine nearest = HytaleLine.nearest(row.version());
        require(nearest == row.nearest(), label + ": nearest line " + nearest + ", expected " + row.nearest());
        RefixesMixinPlugin.Gate gate = RefixesMixinPlugin.gate(row.version(), otherServerVersions);
        require(gate == row.gate(), label + ": gate " + gate + ", expected " + row.gate());
        if (gate != RefixesMixinPlugin.Gate.DISABLED) {
            require(set != null, label + ": patches apply although no @IfHytale set matches");
            require(set == nearest, label + ": set and target are from different lines");
        }
        System.out.println("  " + label + ": set " + set + ", target " + nearest.target() + ", " + gate);
    }

    private static void order(String target, HytaleLine.Relation expected, String... running) {
        for (String version : running) {
            HytaleLine.Relation relation = HytaleLine.relation(target, version);
            require(relation == expected, "target " + target + " running " + version + " must be " + expected + ", got " + relation);
        }
    }

    private static Set<String> ranges() throws Exception {
        Path jar = Path.of(RefixesMixinPlugin.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Set<String> ranges = new HashSet<>();
        try (JarFile file = new JarFile(jar.toFile())) {
            for (JarEntry entry : Collections.list(file.entries())) {
                if (!entry.getName().startsWith("cc/irori/refixes/") || !entry.getName().endsWith(".class")) continue;
                ClassNode node = new ClassNode();
                try (var input = file.getInputStream(entry)) {
                    new ClassReader(input.readAllBytes()).accept(node, ClassReader.SKIP_CODE);
                }
                collect(node.invisibleAnnotations, ranges);
                collect(node.visibleAnnotations, ranges);
                node.methods.forEach(method -> {
                    collect(method.invisibleAnnotations, ranges);
                    collect(method.visibleAnnotations, ranges);
                });
                node.fields.forEach(field -> {
                    collect(field.invisibleAnnotations, ranges);
                    collect(field.visibleAnnotations, ranges);
                });
            }
        }
        return ranges;
    }

    private static void collect(List<AnnotationNode> annotations, Set<String> ranges) {
        if (annotations == null) return;
        for (AnnotationNode annotation : annotations) {
            if (annotation.desc.equals(IF_HYTALE)) ranges.add((String) annotation.values.get(1));
        }
    }

    private static String olderPre() {
        int separator = PRE.lastIndexOf('.');
        String prefix = PRE.substring(0, separator);
        return prefix.endsWith("-pre") ? prefix + ".0" : prefix;
    }

    private VersionTableRegression() {}
}
