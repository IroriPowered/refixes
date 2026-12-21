package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.GeneratorBufferCapacity;
import com.hypixel.hytale.builtin.hytalegenerator.bounds.Bounds3i;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.buffertype.BufferSignature;
import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeDistanceStage;
import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeStage;
import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.Stage;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.hypixel.hytale.builtin.hytalegenerator.engine.chunkgenerator.StagedChunkGenerator$Builder")
public abstract class MixinGeneratorBufferCapacity {
    @Shadow
    @Final
    private List<Stage> stages;

    @ModifyReturnValue(method = "resolveBufferCapacity", at = @At("RETURN"), require = 2, allow = 2)
    private int refixes$keepReadBuffers(
            int capacity,
            @Local(argsOnly = true) BufferSignature bufferSignature,
            @Local(argsOnly = true) Bounds3i[] stagesOutputBounds) {
        if (bufferSignature.type != BufferSignature.Type.Buffer2d
                || !GeneratorBufferCapacity.usesDefaultPolicy(bufferSignature)) return capacity;
        for (int i = 0; i < stagesOutputBounds.length; i++) {
            Stage producer = stages.get(i);
            if (!producer.getOutputTypes().contains(bufferSignature)) continue;
            boolean biome = producer.getClass() == BiomeStage.class;
            if (!biome && producer.getClass() != BiomeDistanceStage.class) return capacity;
            for (int j = i + 1; j < stages.size(); j++) {
                if (stages.get(j).getRelativeInputTypesAndBounds_containerGrid().containsKey(bufferSignature))
                    return GeneratorBufferCapacity.cappedCapacity(capacity, stagesOutputBounds[i], biome);
            }
            break;
        }
        return capacity;
    }
}
