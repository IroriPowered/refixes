package cc.irori.refixes.early.util;

import cc.irori.refixes.early.duck.TrackedColumnSectionFence;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

public final class SectionFenceState {

    private Int2LongOpenHashMap fullFloor;
    private Int2LongOpenHashMap deltaWritten;
    private Int2LongOpenHashMap fluidFloor;
    private Int2LongOpenHashMap fluidDeltaWritten;
    private IntOpenHashSet dirtyWhileLoading;

    public void markLoadStart(int y, long sequence, IntSet loading, IntSet loaded) {
        if (fullFloor == null) fullFloor = new Int2LongOpenHashMap(4);
        fullFloor.put(y, sequence);
        if (fluidFloor == null) fluidFloor = new Int2LongOpenHashMap(4);
        fluidFloor.put(y, sequence);
        if (dirtyWhileLoading != null) {
            dirtyWhileLoading.remove(y);
            dirtyWhileLoading.removeIf(k -> !loading.contains(k));
        }
        int live = loading.size() + loaded.size() + 1;
        if (fullFloor.size() > 2 * live) prune(fullFloor, y, loading, loaded);
        if (deltaWritten != null && deltaWritten.size() > 2 * live) prune(deltaWritten, y, loading, loaded);
        if (fluidFloor.size() > 2 * live) prune(fluidFloor, y, loading, loaded);
        if (fluidDeltaWritten != null && fluidDeltaWritten.size() > 2 * live)
            prune(fluidDeltaWritten, y, loading, loaded);
    }

    private static void prune(Int2LongOpenHashMap map, int keep, IntSet loading, IntSet loaded) {
        map.keySet().removeIf(k -> k != keep && !loading.contains(k) && !loaded.contains(k));
    }

    public void forget(int y) {
        if (fullFloor != null) fullFloor.remove(y);
        if (deltaWritten != null) deltaWritten.remove(y);
        if (fluidFloor != null) fluidFloor.remove(y);
        if (fluidDeltaWritten != null) fluidDeltaWritten.remove(y);
        if (dirtyWhileLoading != null) dirtyWhileLoading.remove(y);
    }

    public boolean noteDelta(int y, long sequence, boolean fluid, IntSet loaded) {
        if (!loaded.contains(y)) return false;
        if (fluid) {
            if (fluidDeltaWritten == null) fluidDeltaWritten = new Int2LongOpenHashMap(4);
            fluidDeltaWritten.put(y, sequence);
            return true;
        }
        if (deltaWritten == null) deltaWritten = new Int2LongOpenHashMap(4);
        deltaWritten.put(y, sequence);
        return true;
    }

    public int decideSnapshot(int y, long ticket, boolean fluid, IntSet loading, IntSet loaded) {
        Int2LongOpenHashMap floor = fluid ? fluidFloor : fullFloor;
        Int2LongOpenHashMap written = fluid ? fluidDeltaWritten : deltaWritten;
        if (!loaded.contains(y)) {
            if (loading.contains(y) && (floor == null || floor.get(y) < ticket)) return TrackedColumnSectionFence.DIRTY;
            return TrackedColumnSectionFence.SKIP;
        }
        if (floor != null && floor.get(y) > ticket) return TrackedColumnSectionFence.SKIP;
        if (written != null && written.get(y) > ticket) return TrackedColumnSectionFence.RELOAD;
        return TrackedColumnSectionFence.WRITE;
    }

    public void commitSnapshot(int y, long ticket, boolean fluid) {
        if (fluid) {
            if (fluidFloor == null) fluidFloor = new Int2LongOpenHashMap(4);
            if (fluidFloor.get(y) < ticket) fluidFloor.put(y, ticket);
            return;
        }
        if (fullFloor == null) fullFloor = new Int2LongOpenHashMap(4);
        if (fullFloor.get(y) < ticket) fullFloor.put(y, ticket);
    }

    public boolean markDirtyIfLoading(int y, IntSet loading) {
        if (!loading.contains(y)) return false;
        if (dirtyWhileLoading == null) dirtyWhileLoading = new IntOpenHashSet(4);
        dirtyWhileLoading.add(y);
        return true;
    }

    public boolean takeDirty(int y) {
        return dirtyWhileLoading != null && dirtyWhileLoading.remove(y);
    }
}
