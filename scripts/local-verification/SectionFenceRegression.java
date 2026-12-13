package cc.irori.refixes.early.util;

import static cc.irori.refixes.early.duck.TrackedColumnSectionFence.DIRTY;
import static cc.irori.refixes.early.duck.TrackedColumnSectionFence.RELOAD;
import static cc.irori.refixes.early.duck.TrackedColumnSectionFence.SKIP;
import static cc.irori.refixes.early.duck.TrackedColumnSectionFence.WRITE;
import static local.hyinit.verify.RegressionRunner.require;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

public final class SectionFenceRegression {
    private static final int Y = 3;

    public static void main(String[] args) {
        IntOpenHashSet loading = new IntOpenHashSet();
        IntOpenHashSet loaded = new IntOpenHashSet();

        SectionFenceState fence = new SectionFenceState();
        loaded.add(Y);
        fence.markLoadStart(Y, 1, loading, loaded);
        require(fence.noteDelta(Y, 10, false, loaded), "a delta for a loaded section must be recorded");
        require(fence.decideSnapshot(Y, 5, false, loading, loaded) == RELOAD, "a delta after the ticket must reload");
        require(fence.decideSnapshot(Y, 10, false, loading, loaded) == WRITE, "a ticket at the delta may write");
        require(fence.decideSnapshot(Y, 5, true, loading, loaded) == WRITE, "a block delta must not fence fluids");

        fence.commitSnapshot(Y, 20, false);
        require(fence.decideSnapshot(Y, 15, false, loading, loaded) == SKIP, "a ticket below the floor must skip");
        fence.commitSnapshot(Y, 12, false);
        require(fence.decideSnapshot(Y, 15, false, loading, loaded) == SKIP, "an older commit must not lower the floor");

        fence = new SectionFenceState();
        loaded.clear();
        loading.add(Y);
        fence.markLoadStart(Y, 30, loading, loaded);
        require(fence.decideSnapshot(Y, 31, false, loading, loaded) == DIRTY, "a snapshot while loading must be dirty");
        require(fence.decideSnapshot(Y, 29, false, loading, loaded) == SKIP, "a snapshot before the load start must skip");
        require(fence.markDirtyIfLoading(Y, loading), "a loading section must take the dirty mark");
        require(fence.takeDirty(Y), "the load end must find the dirty mark and reload");
        require(!fence.takeDirty(Y), "the dirty mark must be taken once");
        require(!fence.noteDelta(Y, 32, false, loaded), "a delta for a section that is not loaded is not recorded");

        fence = new SectionFenceState();
        loading.clear();
        loaded.add(Y);
        fence.markLoadStart(Y, 0, loading, loaded);
        long newestDelta = 0;
        java.util.Random random = new java.util.Random(7);
        for (int step = 0; step < 10_000; step++) {
            long sequence = step + 1L;
            if (random.nextBoolean()) {
                fence.noteDelta(Y, sequence, false, loaded);
                newestDelta = sequence;
            } else {
                long ticket = sequence - random.nextInt(20);
                int decision = fence.decideSnapshot(Y, ticket, false, loading, loaded);
                require(decision != WRITE || ticket >= newestDelta,
                        "snapshot " + ticket + " overwrote delta " + newestDelta);
                if (decision == WRITE) fence.commitSnapshot(Y, ticket, false);
            }
        }

        fence.forget(Y);
        require(fence.decideSnapshot(Y, 1, false, loading, loaded) == WRITE, "a forgotten section starts unfenced");
        System.out.println("SectionFenceRegression passed");
    }
}
