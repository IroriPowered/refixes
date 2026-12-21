package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.SectionScratch;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.EnvironmentSection;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({BlockSection.class, EnvironmentSection.class})
public abstract class MixinSectionSerializationScope {
    @WrapMethod(method = "serialize(Lcom/hypixel/hytale/codec/ExtraInfo;)[B", require = 1, allow = 1)
    private byte[] refixes$scopeScratch(ExtraInfo info, Operation<byte[]> original) {
        SectionScratch scratch = SectionScratch.enter();
        try {
            return original.call(info);
        } finally {
            scratch.exit();
        }
    }
}
