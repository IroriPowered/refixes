package cc.irori.refixes.early.util;

import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;

public final class EmptyBlockSection {
    public static final BlockSection INSTANCE = new BlockSection();

    private EmptyBlockSection() {}
}
