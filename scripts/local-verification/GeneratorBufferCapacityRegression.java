package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.hyinit.shared.HyinitDiagnostics;
import cc.irori.refixes.early.EarlyOptions;
import com.hypixel.hytale.builtin.hytalegenerator.bounds.Bounds3i;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.buffer.Buffer2d;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.buffertype.BufferSignature;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.buffertype.ParametrizedBufferSignature;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.containers.Container;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.containers.CountedPixelContainer;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.containers.SimplePixelContainer;
import com.hypixel.hytale.builtin.hytalegenerator.engine.chunkgenerator.StagedChunkGenerator.Builder;
import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeDistanceStage;
import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.BiomeStage;
import com.hypixel.hytale.builtin.hytalegenerator.engine.stages.TintStage;
import com.hypixel.hytale.builtin.hytalegenerator.workerindexer.WorkerIndexer;
import com.hypixel.hytale.builtin.hytalegenerator.worldstructure.WorldStructure;
import java.lang.reflect.Proxy;
import java.util.function.Supplier;
import org.joml.Vector3i;

final class GeneratorBufferCapacityRegression {
    static void run(boolean enabled) throws Exception {
        boolean fixed = HyinitDiagnostics.hytaleVersionMatches("<0.9.0-0");
        int nativeCapacity = fixed ? 400 : (int) (400 * Math.PI / 4);
        int biomeExtra = enabled ? 10485 : 0;
        int distanceExtra = enabled ? 1392 : 0;
        check(fixed, false, nativeCapacity + biomeExtra, nativeCapacity + distanceExtra);
        if (!fixed) check(false, true, nativeCapacity + biomeExtra, 7);
        if (enabled) {
            try {
                EarlyOptions.GENERATOR_BUFFER_MAX_MIB.setSupplier(() -> 8);
                EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.setSupplier(() -> 100);
                check(fixed, false, nativeCapacity + 16384, nativeCapacity);
                EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.setSupplier(() -> 0);
                check(fixed, false, nativeCapacity, nativeCapacity + 1024);
                EarlyOptions.GENERATOR_BUFFER_MAX_MIB.setSupplier(() -> 32);
                EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.setSupplier(() -> -1);
                check(fixed, false, nativeCapacity + 3855, nativeCapacity + 3855);
                EarlyOptions.GENERATOR_BUFFER_MAX_MIB.setSupplier(() -> 16);
                EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.setSupplier(() -> 32);
                check(fixed, false, nativeCapacity + 10485, nativeCapacity + 1392);
                if (!fixed) check(false, true, nativeCapacity + 10485, 7);
                EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.setSupplier(() -> 101);
                check(fixed, false, nativeCapacity + 1927, nativeCapacity + 1927);
                EarlyOptions.GENERATOR_BUFFER_MAX_MIB.setSupplier(() -> 0);
                EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.setSupplier(() -> 100);
                check(fixed, false, 151 * 151, 151 * 151);
            } finally {
                EarlyOptions.GENERATOR_BUFFER_MAX_MIB.setSupplier(null);
                EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.setSupplier(null);
            }
        }
        System.out.println("[LocalVerify] Generator buffer capacity PASS: " + (enabled ? "capped" : "native")
                + (fixed ? "" : ", custom capacity preserved"));
    }

    private static void check(boolean fixed, boolean custom, int expectedBiome, int expectedDistance) throws Exception {
        var builder = new Builder().withBufferCapacity(1, 0, 1);
        var biome = fixed
                ? signature("Biome", 0, BiomeStage.biomeContainerClass, BiomeStage.biomeClass,
                        () -> new CountedPixelContainer<>(BiomeStage.biomeClass), null)
                : (ParametrizedBufferSignature) Builder.class.getField("BIOME_OUTPUT_BUFFER_TYPE").get(builder);
        Object policy = null;
        if (!fixed) {
            Class<?> type = BufferSignature.class.getField("capacityFunction").getType();
            policy = custom ? Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                    (proxy, method, args) -> {
                        if (!method.getName().equals("calculateCapacityFromBounds")) throw new AssertionError(method);
                        return 7;
                    }) : type.getField("DEFAULT_2D").get(null);
        }
        var distance = signature("BiomeDistance", 1, BiomeDistanceStage.biomeDistanceContainerClass,
                BiomeDistanceStage.biomeDistanceClass, () -> new SimplePixelContainer<>(BiomeDistanceStage.biomeDistanceClass), policy);
        var workers = new WorkerIndexer.Data<WorldStructure>(1, () -> {
            throw new AssertionError("Sizing a buffer must not run a generator worker");
        });
        builder.appendStage(new BiomeStage("Biome", biome, workers))
                .appendStage(new BiomeDistanceStage("Distance", biome, distance, 16))
                .appendStage(new TintStage("Tint", biome, distance, builder.TINT_OUTPUT_BUFFER_TYPE, 0, workers));
        var bounds = new Bounds3i(new Vector3i(), new Vector3i(20, 1, 20));
        var outputs = new Bounds3i[] {bounds, bounds, bounds};
        var capacity = Buffer2d.class.getDeclaredField("capacity");
        capacity.setAccessible(true);
        int actual = capacity.getInt(builder.createBuffer(biome, outputs));
        require(actual == expectedBiome, "Biome: expected " + expectedBiome + ", got " + actual);
        actual = capacity.getInt(builder.createBuffer(distance, outputs));
        require(actual == expectedDistance, "BiomeDistance (custom=" + custom + "): expected " + expectedDistance + ", got " + actual);
    }

    private static ParametrizedBufferSignature signature(String name, int index, Class<?> container, Class<?> parameter,
            Supplier<Container> factory, Object policy) throws Exception {
        var type = ParametrizedBufferSignature.class;
        if (policy == null) {
            return type.getConstructor(String.class, int.class, Class.class, Class.class, Supplier.class, BufferSignature.Type.class)
                    .newInstance(name, index, container, parameter, factory, BufferSignature.Type.Buffer2d);
        }
        return type.getConstructor(String.class, int.class, Class.class, Class.class, Supplier.class, BufferSignature.Type.class,
                        BufferSignature.class.getField("capacityFunction").getType())
                .newInstance(name, index, container, parameter, factory, BufferSignature.Type.Buffer2d, policy);
    }
}
