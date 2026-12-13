package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.palette.AbstractSectionPalette;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.concurrent.locks.StampedLock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@IfHytale("<0.9.0-0")
@Mixin(FluidSection.class)
public abstract class MixinFluidSectionSerializeLock {

    @Shadow
    @Final
    private StampedLock lock;

    @Shadow
    private AbstractSectionPalette typePalette;

    @Shadow
    private byte[] levelData;

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 body of FluidSection.serialize: the buffer is sized under the read lock.
     */
    @Overwrite
    private byte[] serialize(ExtraInfo extraInfo) {
        long stamp = lock.readLock();
        try {
            byte[] buf = new byte
                    [1
                            + typePalette.serializedByteSize(Fluid.KEY_MEMORY_SERIALIZER)
                            + 1
                            + (levelData != null ? levelData.length : 0)];
            MemorySegment data = MemorySegment.ofArray(buf);
            data.set(ValueLayout.JAVA_BYTE, 0, (byte)
                    typePalette.getPaletteType().ordinal());
            int offset = 1 + typePalette.serialize(Fluid.KEY_MEMORY_SERIALIZER, data, 1);
            if (levelData != null) {
                data.set(ValueLayout.JAVA_BOOLEAN, offset, true);
                MemorySegment.copy(levelData, 0, data, ValueLayout.JAVA_BYTE, offset + 1, levelData.length);
            } else {
                data.set(ValueLayout.JAVA_BOOLEAN, offset, false);
            }
            return buf;
        } finally {
            lock.unlockRead(stamp);
        }
    }
}
