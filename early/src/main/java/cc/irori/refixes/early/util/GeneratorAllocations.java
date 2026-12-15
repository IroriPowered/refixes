package cc.irori.refixes.early.util;

import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeDistanceStage;
import java.util.List;

public final class GeneratorAllocations {
    private GeneratorAllocations() {}

    public static <T> List<T> singleton(List<T> cached, T value) {
        if (cached != null && cached.getFirst() == value) {
            if (PatchCounters.ENABLED) {
                PatchCounters.GENERATOR_ALLOCATIONS.countReached();
                PatchCounters.GENERATOR_ALLOCATIONS.countEffect();
            }
            return cached;
        }
        if (PatchCounters.ENABLED) PatchCounters.GENERATOR_ALLOCATIONS.countReached();
        return List.of(value);
    }

    public static boolean isCloserThanCounted(
            List<BiomeDistanceStage.BiomeDistanceEntry> entries, int biomeId, double distance) {
        for (int i = 0, size = entries.size(); i < size; i++) {
            BiomeDistanceStage.BiomeDistanceEntry entry = entries.get(i);
            if (entry.biomeId == biomeId) return distance < entry.distance_voxelGrid;
        }
        return true;
    }

    public static boolean allCountedAndFarther(
            List<BiomeDistanceStage.BiomeDistanceEntry> entries, List<Integer> biomeIds, double distance) {
        for (int i = 0, size = biomeIds.size(); i < size; i++) {
            if (isCloserThanCounted(entries, biomeIds.get(i), distance)) return false;
        }
        return true;
    }

    public static BiomeDistanceStage.BiomeDistanceEntry accountFor(
            List<BiomeDistanceStage.BiomeDistanceEntry> entries,
            BiomeDistanceStage.BiomeDistanceEntry cached,
            int biomeId,
            double distance) {
        if (cached != null && cached.biomeId == biomeId) {
            if (cached.distance_voxelGrid > distance) cached.distance_voxelGrid = distance;
            return cached;
        }
        for (int i = 0, size = entries.size(); i < size; i++) {
            BiomeDistanceStage.BiomeDistanceEntry entry = entries.get(i);
            if (entry.biomeId == biomeId) {
                if (entry.distance_voxelGrid > distance) entry.distance_voxelGrid = distance;
                return entry;
            }
        }
        BiomeDistanceStage.BiomeDistanceEntry entry = new BiomeDistanceStage.BiomeDistanceEntry();
        entry.biomeId = biomeId;
        entry.distance_voxelGrid = distance;
        entries.add(entry);
        return entry;
    }

    public static double distanceToClosestOtherBiome(
            List<BiomeDistanceStage.BiomeDistanceEntry> entries, int thisBiomeId) {
        double smallest = BiomeDistanceStage.DEFAULT_DISTANCE_TO_BIOME_EDGE;
        for (int i = 0, size = entries.size(); i < size; i++) {
            BiomeDistanceStage.BiomeDistanceEntry entry = entries.get(i);
            if (entry.biomeId == thisBiomeId) continue;
            smallest = Math.min(smallest, entry.distance_voxelGrid);
        }
        return smallest;
    }
}
