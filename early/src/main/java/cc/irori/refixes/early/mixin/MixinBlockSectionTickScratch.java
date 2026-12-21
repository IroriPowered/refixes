package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.SectionScratch;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.BitSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockSection.class)
public abstract class MixinBlockSectionTickScratch {
    @WrapOperation(
            method = "serialize(Lcom/hypixel/hytale/codec/ExtraInfo;)[B",
            at = @At(value = "INVOKE", target = "Ljava/util/BitSet;clone()Ljava/lang/Object;"),
            require = 1,
            allow = 1)
    private Object refixes$copyTickBits(BitSet source, Operation<Object> original) {
        BitSet copy = SectionScratch.copyTicks(source);
        return copy != null ? copy : original.call(source);
    }
}
