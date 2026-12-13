package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.TrackedColumnSectionFence;
import cc.irori.refixes.early.util.SectionFenceState;
import it.unimi.dsi.fastutil.ints.IntSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker$TrackedColumn")
public abstract class MixinTrackedColumnSectionFence implements TrackedColumnSectionFence {

    @Shadow
    @Final
    private IntSet loadingSections;

    @Shadow
    @Final
    private IntSet loadedSections;

    @Unique
    private final SectionFenceState refixes$fence = new SectionFenceState();

    @Override
    public void refixes$markLoadStart(int y, long sequence) {
        refixes$fence.markLoadStart(y, sequence, loadingSections, loadedSections);
    }

    @Override
    public void refixes$forget(int y) {
        refixes$fence.forget(y);
    }

    @Override
    public boolean refixes$noteDelta(int y, long sequence, boolean fluid) {
        return refixes$fence.noteDelta(y, sequence, fluid, loadedSections);
    }

    @Override
    public int refixes$decideSnapshot(int y, long ticket, boolean fluid) {
        return refixes$fence.decideSnapshot(y, ticket, fluid, loadingSections, loadedSections);
    }

    @Override
    public void refixes$commitSnapshot(int y, long ticket, boolean fluid) {
        refixes$fence.commitSnapshot(y, ticket, fluid);
    }

    @Override
    public boolean refixes$isLoading(int y) {
        return loadingSections.contains(y);
    }

    @Override
    public boolean refixes$markDirtyIfLoading(int y) {
        return refixes$fence.markDirtyIfLoading(y, loadingSections);
    }

    @Override
    public boolean refixes$takeDirty(int y) {
        return refixes$fence.takeDirty(y);
    }
}
