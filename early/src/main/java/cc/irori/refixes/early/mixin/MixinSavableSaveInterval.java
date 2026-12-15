package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.duck.SaveInterval;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.Savable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ChunkSection.class)
public abstract class MixinSavableSaveInterval extends Savable implements SaveInterval {
    @Unique
    private volatile boolean refixes$canDefer;

    @Unique
    private long refixes$deferUntil;

    @Override
    public void refixes$markBackgroundChange() {
        super.markNeedsSaving();
    }

    @Override
    public void markNeedsSaving() {
        refixes$canDefer = false;
        super.markNeedsSaving();
    }

    @Override
    public void setSaving(boolean saving) {
        if (saving) {
            refixes$deferUntil = System.nanoTime() + EarlyOptions.BACKGROUND_SAVE_WAIT_SECONDS.get() * 1_000_000_000L;
            refixes$canDefer = true;
        }
        super.setSaving(saving);
    }

    @Override
    public boolean refixes$savedRecently(long now) {
        return refixes$canDefer && now - refixes$deferUntil < 0;
    }
}
