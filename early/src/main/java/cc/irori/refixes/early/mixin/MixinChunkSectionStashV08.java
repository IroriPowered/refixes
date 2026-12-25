package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import cc.irori.refixes.early.duck.SectionStashOrigin;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@IfHytale("<0.9.0-0")
@Mixin(ChunkSection.class)
public abstract class MixinChunkSectionStashV08 implements SectionStashOrigin {

    @Unique
    private boolean refixes$stashed;

    @Override
    public boolean refixes$hasStash() {
        return refixes$stashed;
    }

    @Override
    public void refixes$setStash(boolean stashed) {
        refixes$stashed = stashed;
    }
}
