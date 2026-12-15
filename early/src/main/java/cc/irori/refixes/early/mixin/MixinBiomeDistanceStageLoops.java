package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.accessor.BiomeDistanceCounterAccess;
import cc.irori.refixes.early.util.GeneratorAllocations;
import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeDistanceStage;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(BiomeDistanceStage.class)
public abstract class MixinBiomeDistanceStageLoops {
    @Redirect(
            method = "createDistanceTracker",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/builtin/hytalegenerator/engine/stages/BiomeDistanceStage;allBiomesAreCountedAndFarther(Lcom/hypixel/hytale/builtin/hytalegenerator/engine/stages/BiomeDistanceStage$BiomeDistanceCounter;Ljava/util/List;D)Z"),
            require = 1,
            allow = 1)
    private boolean refixes$allCountedAndFarther(@Coerce Object counter, List<Integer> biomeIds, double distance) {
        return GeneratorAllocations.allCountedAndFarther(
                ((BiomeDistanceCounterAccess) counter).refixes$entries(), biomeIds, distance);
    }

    @Mixin(targets = "com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeDistanceStage$BiomeDistanceCounter")
    public abstract static class Counter implements BiomeDistanceCounterAccess {
        @Shadow
        @org.spongepowered.asm.mixin.Final
        List<BiomeDistanceStage.BiomeDistanceEntry> entries;

        @Shadow
        BiomeDistanceStage.BiomeDistanceEntry cachedEntry;

        @Override
        public List<BiomeDistanceStage.BiomeDistanceEntry> refixes$entries() {
            return entries;
        }

        @Overwrite
        boolean isCloserThanCounted(int biomeId, double distance_voxelGrid) {
            return GeneratorAllocations.isCloserThanCounted(entries, biomeId, distance_voxelGrid);
        }

        @Overwrite
        void accountFor(int biomeId, double distance_voxelGrid) {
            cachedEntry = GeneratorAllocations.accountFor(entries, cachedEntry, biomeId, distance_voxelGrid);
        }
    }

    @Mixin(BiomeDistanceStage.BiomeDistanceEntries.class)
    public abstract static class Entries {
        @Shadow
        @org.spongepowered.asm.mixin.Final
        public List<BiomeDistanceStage.BiomeDistanceEntry> entries;

        @Overwrite
        public double distanceToClosestOtherBiome(int thisBiomeId) {
            return GeneratorAllocations.distanceToClosestOtherBiome(entries, thisBiomeId);
        }
    }
}
