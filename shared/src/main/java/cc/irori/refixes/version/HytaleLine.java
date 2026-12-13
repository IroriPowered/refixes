package cc.irori.refixes.version;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public enum HytaleLine {
    V08("0.8.0", List.of("0.8.1"), ">=0.8.0-pre.1 <0.9.0-0", 0, 8, 0, 1),
    V09("0.9.0-pre.1", List.of("0.9.0-pre.1.1"), ">=0.9.0-0", 0, 9, 0, 0);

    public enum Relation {
        TARGET,
        OLDER,
        NEWER_SAME_MINOR,
        NEWER_MINOR,
        UNKNOWN
    }

    private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)(?:-pre\\.(\\d+))?((?:\\.\\d+)*)");
    private static final Pattern RELEASE_BUILD = Pattern.compile("\\d+\\.\\d+\\.\\d+(?:\\.\\d+)+");
    private static final int BUILD = 4;

    private final String target;
    private final List<String> verified;
    private final String range;
    private final int[] first;

    HytaleLine(String target, List<String> verified, String range, int... first) {
        this.target = target;
        this.verified = verified;
        this.range = range;
        this.first = first;
    }

    public String target() {
        return target;
    }

    public List<String> verified() {
        return verified;
    }

    public String range() {
        return range;
    }

    public boolean covers(String version) {
        int[] parsed = version == null ? null : parse(version.trim(), false);
        if (parsed == null) return false;
        if (this == values()[values().length - 1])
            return !RELEASE_BUILD.matcher(version.trim()).matches() && Arrays.compare(parsed, first) >= 0;
        return HytaleVersions.matches(range, version);
    }

    public static HytaleLine nearest(String version) {
        HytaleLine nearest = values()[0];
        int[] parsed = version == null ? null : parse(version.trim(), false);
        if (parsed == null) return nearest;
        for (HytaleLine line : values()) {
            if (Arrays.compare(parsed, line.first) >= 0) nearest = line;
        }
        return nearest;
    }

    public Relation gate(String running) {
        Relation relation = relation(target, running);
        if (relation == Relation.NEWER_SAME_MINOR && verified(running)) relation = Relation.TARGET;
        if (covers(running) || relation == Relation.OLDER) return relation;
        return Relation.UNKNOWN;
    }

    public static boolean isTarget(String running) {
        return nearest(running).gate(running) == Relation.TARGET;
    }

    public static Relation relation(String target, String running) {
        int[] built = parse(target, true);
        int[] current = parse(running, true);
        if (built == null || current == null) return Relation.UNKNOWN;
        if (Arrays.equals(current, 0, BUILD, built, 0, BUILD) && Arrays.compare(current, built) >= 0)
            return Relation.TARGET;
        if (Arrays.compare(current, built) < 0) return Relation.OLDER;
        return current[0] == built[0] && current[1] == built[1] ? Relation.NEWER_SAME_MINOR : Relation.NEWER_MINOR;
    }

    public static String minor(String version) {
        int[] parsed = parse(version, true);
        return parsed == null ? version : parsed[0] + "." + parsed[1];
    }

    private boolean verified(String running) {
        for (String version : verified) {
            if (relation(version, running) == Relation.TARGET) return true;
        }
        return false;
    }

    private static int[] parse(String version, boolean build) {
        if (version == null) return null;
        Matcher matcher = VERSION.matcher(version);
        if (!matcher.matches()) return null;
        String[] hotfix = !build || matcher.group(5).isEmpty()
                ? new String[0]
                : matcher.group(5).substring(1).split("\\.");
        int[] parsed = new int[BUILD + hotfix.length];
        try {
            for (int i = 0; i < 3; i++) parsed[i] = Integer.parseInt(matcher.group(i + 1));
            parsed[3] = matcher.group(4) == null ? Integer.MAX_VALUE : Integer.parseInt(matcher.group(4));
            for (int i = 0; i < hotfix.length; i++) parsed[BUILD + i] = Integer.parseInt(hotfix[i]);
        } catch (NumberFormatException tooLarge) {
            return null;
        }
        return parsed;
    }
}
