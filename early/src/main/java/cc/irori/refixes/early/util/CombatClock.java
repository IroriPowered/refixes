package cc.irori.refixes.early.util;

import com.hypixel.hytale.server.core.entity.damage.DamageDataComponent;
import java.time.Duration;
import java.time.Instant;

// Each world runs its own clock, so combat timestamps move with an entity onto the clock of the world it joins.
public final class CombatClock {

    private CombatClock() {}

    public static void rebase(DamageDataComponent data, Instant sourceNow, Instant targetNow) {
        Duration shift = Duration.between(sourceNow, targetNow);
        if (shift.isZero()) return;
        data.setLastCombatAction(shift(data.getLastCombatAction(), shift));
        data.setLastDamageTime(shift(data.getLastDamageTime(), shift));
        Instant charge = data.getLastChargeTime();
        if (charge != null) {
            data.setLastChargeTime(shift(charge, shift));
        }
    }

    private static Instant shift(Instant value, Duration shift) {
        return value.equals(Instant.MIN) ? value : value.plus(shift);
    }
}
