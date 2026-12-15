package cc.irori.refixes.early.duck;

import com.hypixel.hytale.server.core.universe.world.World;

public interface EffectRefreshScheduler {

    void refixes$resendBeforeViewersExpire(float dt, World world);
}
