package cc.irori.refixes.early.util;

import static local.hyinit.verify.RegressionRunner.require;

import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeDistanceStage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public final class GeneratorAllocationsRegression {
    private static final int SEEDS = 2_000;

    public static void main(String[] args) throws Exception {
        Class<?> counterClass =
                Class.forName("com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeDistanceStage$BiomeDistanceCounter");
        Constructor<?> newCounter = counterClass.getDeclaredConstructor();
        Method accountFor = counterClass.getDeclaredMethod("accountFor", int.class, double.class);
        Method isCloser = counterClass.getDeclaredMethod("isCloserThanCounted", int.class, double.class);
        Field entriesField = counterClass.getDeclaredField("entries");
        Method allFarther = BiomeDistanceStage.class.getDeclaredMethod(
                "allBiomesAreCountedAndFarther", counterClass, List.class, double.class);
        for (var member : List.of(newCounter, accountFor, isCloser, entriesField, allFarther)) member.setAccessible(true);

        long checks = 0;
        for (int seed = 0; seed < SEEDS; seed++) {
            SplittableRandom random = new SplittableRandom(seed);
            int biomes = 1 + random.nextInt(seed % 3 == 0 ? 3 : 12);
            Object vanilla = newCounter.newInstance();
            @SuppressWarnings("unchecked")
            List<BiomeDistanceStage.BiomeDistanceEntry> vanillaEntries =
                    (List<BiomeDistanceStage.BiomeDistanceEntry>) entriesField.get(vanilla);
            List<BiomeDistanceStage.BiomeDistanceEntry> patched = new ArrayList<>(3);
            BiomeDistanceStage.BiomeDistanceEntry cached = null;
            int steps = 1 + random.nextInt(400);
            for (int step = 0; step < steps; step++) {
                int biome = random.nextInt(biomes);
                double distance = distance(random);
                switch (random.nextInt(4)) {
                    case 0, 1 -> {
                        accountFor.invoke(vanilla, biome, distance);
                        cached = GeneratorAllocations.accountFor(patched, cached, biome, distance);
                    }
                    case 2 -> require(
                            (boolean) isCloser.invoke(vanilla, biome, distance)
                                    == GeneratorAllocations.isCloserThanCounted(patched, biome, distance),
                            "isCloserThanCounted differs at seed " + seed + " step " + step);
                    default -> {
                        List<Integer> ids = uniqueIds(random, biomes);
                        require(
                                (boolean) allFarther.invoke(null, vanilla, ids, distance)
                                        == GeneratorAllocations.allCountedAndFarther(patched, ids, distance),
                                "allBiomesAreCountedAndFarther differs at seed " + seed + " step " + step);
                    }
                }
                requireSame(vanillaEntries, patched, seed, step);
                checks++;
            }
            BiomeDistanceStage.BiomeDistanceEntries result = new BiomeDistanceStage.BiomeDistanceEntries(vanillaEntries);
            for (int biome = -1; biome <= biomes; biome++) {
                require(
                        Double.compare(
                                        result.distanceToClosestOtherBiome(biome),
                                        GeneratorAllocations.distanceToClosestOtherBiome(patched, biome))
                                == 0,
                        "distanceToClosestOtherBiome differs at seed " + seed + " biome " + biome);
            }
        }
        singleton();
        System.out.println("GeneratorAllocationsRegression PASS " + SEEDS + " random counters, " + checks + " steps");
    }

    private static double distance(SplittableRandom random) {
        return switch (random.nextInt(5)) {
            case 0 -> 0d;
            case 1 -> random.nextInt(20);
            case 2 -> Math.sqrt(random.nextInt(800));
            default -> random.nextDouble() * 40d;
        };
    }

    private static List<Integer> uniqueIds(SplittableRandom random, int biomes) {
        if (random.nextBoolean()) return List.of(random.nextInt(biomes));
        List<Integer> ids = new ArrayList<>(1);
        int count = 1 + random.nextInt(Math.min(biomes, 4));
        while (ids.size() < count) {
            Integer id = random.nextInt(biomes);
            if (!ids.contains(id)) ids.add(id);
        }
        return ids;
    }

    private static void requireSame(
            List<BiomeDistanceStage.BiomeDistanceEntry> vanilla,
            List<BiomeDistanceStage.BiomeDistanceEntry> patched,
            int seed,
            int step) {
        require(vanilla.size() == patched.size(), "entry count differs at seed " + seed + " step " + step);
        for (int i = 0; i < vanilla.size(); i++) {
            require(
                    vanilla.get(i).biomeId == patched.get(i).biomeId
                            && Double.compare(vanilla.get(i).distance_voxelGrid, patched.get(i).distance_voxelGrid) == 0,
                    "entry " + i + " differs at seed " + seed + " step " + step);
        }
    }

    private static void singleton() {
        Integer a = 1000, b = 1000;
        List<Integer> first = GeneratorAllocations.singleton(null, a);
        require(first.equals(List.of(a)) && first.getFirst() == a, "first list must hold the value");
        require(GeneratorAllocations.singleton(first, a) == first, "same value must reuse the list");
        List<Integer> other = GeneratorAllocations.singleton(first, b);
        require(other != first && other.getFirst() == b, "a different instance must get its own list");
        boolean immutable = false;
        try {
            first.add(a);
        } catch (UnsupportedOperationException expected) {
            immutable = true;
        }
        require(immutable, "reused list must stay immutable like List.of");
    }
}
