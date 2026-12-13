package cc.irori.refixes.early.util;

import com.hypixel.hytale.math.data.Int3OpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

public final class CellSet extends LongOpenHashSet {
    public final Int3OpenHashSet cells = new Int3OpenHashSet();

    public boolean add(int x, int y, int z) {
        return cells.add(x, y, z);
    }
}
