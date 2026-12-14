package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.duck.SaveInterval;
import com.hypixel.hytale.server.core.universe.world.storage.Savable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Savable.class)
public class MixinSavableSaveInterval implements SaveInterval {

    @Shadow
    private boolean needsSaving;

    @Unique
    private static final long REFIXES$RESAVE_INTERVAL_NANOS = 5_000_000_000L;

    // Without BlockChangeSaving a multi-block edit can rely on a light mark alone, so nothing may wait.
    @Unique
    private static final boolean REFIXES$DEFER_ENABLED = EarlyOptions.isMixinEnabled("MixinBlockSectionSaveMarks");

    @Unique
    private volatile boolean refixes$canDefer;

    @Unique
    private long refixes$lastSaveStart;

    @Override
    public void refixes$markBackgroundChange() {
        // Light updates and extra palette marks must never re-arm the interval here:
        // a normal mark in the same section must win regardless of call order.
        needsSaving = true;
    }

    @Inject(method = "markNeedsSaving", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$prioritizeNormalSave(CallbackInfo ci) {
        refixes$canDefer = false;
    }

    @Inject(method = "setSaving", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$markSaveStart(boolean saving, CallbackInfo ci) {
        if (!saving) return;
        refixes$lastSaveStart = System.nanoTime();
        refixes$canDefer = true;
    }

    @Override
    public boolean refixes$savedRecently(long now) {
        return REFIXES$DEFER_ENABLED && refixes$canDefer && now - refixes$lastSaveStart < REFIXES$RESAVE_INTERVAL_NANOS;
    }
}
