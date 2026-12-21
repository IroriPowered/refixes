package cc.irori.refixes.early.util;

import com.hypixel.hytale.math.util.ChunkUtil;
import java.util.Arrays;
import java.util.BitSet;

public final class SectionScratch {
    private static final ThreadLocal<SectionScratch> LOCAL = ThreadLocal.withInitial(SectionScratch::new);

    private int depth;
    private char[] table;
    private short[] refs;
    private char[] unique;
    private int[] packed;
    private BitSet ticks;

    private SectionScratch() {}

    public static SectionScratch enter() {
        SectionScratch scratch = LOCAL.get();
        scratch.depth++;
        return scratch;
    }

    public void exit() {
        if (--depth == 0 && ticks != null && ticks.size() > ChunkUtil.SIZE_BLOCKS) ticks = null;
    }

    public static BitSet copyTicks(BitSet source) {
        SectionScratch scratch = LOCAL.get();
        if (scratch.depth != 1 || source.length() > ChunkUtil.SIZE_BLOCKS) return null;
        if (scratch.ticks == null) scratch.ticks = new BitSet();
        else scratch.ticks.clear();
        scratch.ticks.or(source);
        return scratch.ticks;
    }

    public static char[] table(int length) {
        SectionScratch scratch = LOCAL.get();
        if (scratch.depth != 1 || length != ChunkUtil.SIZE_COLUMNS * 2) return new char[length];
        if (scratch.table == null) scratch.table = new char[length];
        else Arrays.fill(scratch.table, (char) 0);
        return scratch.table;
    }

    public static short[] refs(int length) {
        SectionScratch scratch = LOCAL.get();
        if (scratch.depth != 1 || length != ChunkUtil.SIZE_COLUMNS) return new short[length];
        if (scratch.refs == null) scratch.refs = new short[length];
        return scratch.refs;
    }

    public static char[] unique(int length) {
        SectionScratch scratch = LOCAL.get();
        if (scratch.depth != 1 || length != ChunkUtil.SIZE_COLUMNS) return new char[length];
        if (scratch.unique == null) scratch.unique = new char[length];
        return scratch.unique;
    }

    public static int[] packed(int length) {
        SectionScratch scratch = LOCAL.get();
        if (scratch.depth != 1 || length < 1 || length > ChunkUtil.SIZE_BLOCKS) return new int[length];
        if (scratch.packed == null || scratch.packed.length < length) {
            int capacity = Math.max(ChunkUtil.SIZE_COLUMNS, Integer.highestOneBit(length - 1) << 1);
            scratch.packed = new int[capacity];
        }
        return scratch.packed;
    }
}
