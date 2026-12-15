package cc.irori.refixes.early.util;

import com.hypixel.hytale.protocol.EntityEffectUpdate;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.entity.effect.ActiveEntityEffect;
import com.hypixel.hytale.server.core.universe.world.World;

public final class EffectRefreshTimer {
    private static final int RESEND_TICKS = 4;

    public final int id;
    private float client;
    private float server;
    private float margin;
    private long lastTick;
    private EntityEffectUpdate pending;

    public EffectRefreshTimer(int id) {
        this.id = id;
    }

    public static boolean canTrack(EntityEffect effect, ActiveEntityEffect entry) {
        return effect != null
                && !entry.isInfinite()
                && !entry.isDebuff()
                && !entry.isInvulnerable()
                && !effect.isInfinite()
                && !effect.isDebuff()
                && !effect.isInvulnerable()
                && effect.getStatusEffectIcon() == null
                && effect.getApplicationEffects() == null
                && effect.getModelOverride() == null
                && (effect.getModelAttachments() == null || effect.getModelAttachments().length == 0)
                && (effect.getCosmeticsToHide() == null || effect.getCosmeticsToHide().length == 0)
                && effect.getModelChange() == null
                && (effect.getEntityStats() == null || effect.getEntityStats().isEmpty())
                && (effect.getStatModifiers() == null
                        || effect.getStatModifiers().isEmpty());
    }

    public void advertised(float duration) {
        pending = null;
        client = server = duration;
        margin = 0F;
    }

    public boolean hold(EntityEffectUpdate update, World world) {
        if (margin <= 0F
                || client <= margin
                || update.remainingTime <= server
                || !Float.isFinite(update.remainingTime)
                || world.isPaused()
                || world.getTick() > lastTick + 1) {
            return false;
        }
        pending = update;
        server = update.remainingTime;
        return true;
    }

    public EntityEffectUpdate tick(float remaining, float dt, long tick) {
        boolean advanced = remaining < server && (margin == 0F || tick <= lastTick + 1);
        lastTick = tick;
        margin = RESEND_TICKS * dt;
        server = remaining;
        client = advanced ? Math.min(remaining, client - dt) : 0F;
        if (pending == null || client > margin) return null;

        EntityEffectUpdate due = pending;
        pending = null;
        due.remainingTime = remaining;
        return due;
    }
}
