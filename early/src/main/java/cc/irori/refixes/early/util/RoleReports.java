package cc.irori.refixes.early.util;

import java.util.LinkedHashMap;
import java.util.Map;

public final class RoleReports {
    public static final int CAPACITY = 256;

    private final Map<String, Boolean> reported = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > CAPACITY;
        }
    };

    public synchronized boolean first(String roleName) {
        return reported.put(String.valueOf(roleName), Boolean.TRUE) == null;
    }
}
