package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.SaveInterval;
import com.hypixel.hytale.server.core.universe.world.storage.Savable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Savable.class)
public class MixinSavableSaveInterval implements SaveInterval {

    @Unique
    private static final long REFIXES$RESAVE_INTERVAL_NANOS = 5_000_000_000L;

    @Unique
    private boolean refixes$saved;

    @Unique
    private long refixes$lastSaveStart;

    @Inject(method = "setSaving", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$markSaveStart(boolean saving, CallbackInfo ci) {
        if (!saving) return;
        refixes$saved = true;
        refixes$lastSaveStart = System.nanoTime();
    }

    @Override
    public boolean refixes$savedRecently(long now) {
        return refixes$saved && now - refixes$lastSaveStart < REFIXES$RESAVE_INTERVAL_NANOS;
    }
}
