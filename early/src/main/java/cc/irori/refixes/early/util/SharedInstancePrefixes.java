package cc.irori.refixes.early.util;

import cc.irori.refixes.early.EarlyOptions;

public final class SharedInstancePrefixes {

    private SharedInstancePrefixes() {}

    public static boolean isShared(String name) {
        return isShared(
                name,
                EarlyOptions.SHARED_INSTANCES_INCLUDED_PREFIXES.get(),
                EarlyOptions.SHARED_INSTANCES_EXCLUDED_PREFIXES.get());
    }

    public static String normalize(String name) {
        return name.replace('\\', '/');
    }

    public static boolean isShared(String name, String[] included, String[] excluded) {
        String normalized = normalize(name);
        int exclude = longestMatch(normalized, excluded);
        if (!hasEntries(included)) return exclude < 0;
        return longestMatch(normalized, included) > exclude;
    }

    private static boolean hasEntries(String[] prefixes) {
        for (String prefix : prefixes) {
            if (prefix != null) return true;
        }
        return false;
    }

    private static int longestMatch(String name, String[] prefixes) {
        int longest = -1;
        for (String prefix : prefixes) {
            if (prefix == null) continue;
            String normalized = normalize(prefix);
            if (normalized.length() > longest && name.startsWith(normalized)) {
                longest = normalized.length();
            }
        }
        return longest;
    }
}
