package cc.irori.refixes.early;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public final class QuicInitialCongestionWindow {
    public static final String KEY = "QuicInitialCongestionWindowPackets";
    public static final String PROPERTY = "refixes.quic.initialCwndPackets";

    private QuicInitialCongestionWindow() {}

    static long fromConfig(JsonObject config) {
        String property = System.getProperty(PROPERTY);
        if (property != null) {
            try {
                long packets = Long.parseLong(property.trim());
                if (packets >= 0L && packets <= Integer.MAX_VALUE) return packets;
            } catch (NumberFormatException ignored) {
            }
            throw new IllegalStateException("Invalid -D" + PROPERTY + "=" + property + ": it must be 0 (quiche's"
                    + " default) or a positive integer not greater than " + Integer.MAX_VALUE);
        }
        JsonElement early = config.get("Early");
        if (early == null || !early.isJsonObject()) return 0L;
        JsonElement value = early.getAsJsonObject().get(KEY);
        if (value == null) return 0L;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                long packets = Long.parseLong(value.getAsString());
                if (packets >= 0L && packets <= Integer.MAX_VALUE) return packets;
            } catch (NumberFormatException ignored) {
            }
        }
        throw new IllegalStateException("Invalid Refixes config: Early." + KEY + " must be 0 (quiche's default) or a"
                + " positive integer not greater than " + Integer.MAX_VALUE);
    }
}
