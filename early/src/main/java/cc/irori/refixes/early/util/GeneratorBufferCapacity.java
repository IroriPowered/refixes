package cc.irori.refixes.early.util;

import cc.irori.refixes.early.EarlyOptions;
import com.hypixel.hytale.builtin.hytalegenerator.bounds.Bounds3i;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.buffertype.BufferSignature;
import java.lang.reflect.Field;

public final class GeneratorBufferCapacity {
    private static final int MAX_RADIUS = 32;
    private static final int MAX_CAPACITY = 65_536;
    private static final int CONTAINERS_PER_CHUNK = 4;
    static final long BIOME_CONTAINER_BYTES = 512;
    static final long DISTANCE_CONTAINER_BYTES = 8_192;
    private static final long MIB = 1L << 20;

    private GeneratorBufferCapacity() {}

    public static boolean usesDefaultPolicy(BufferSignature signature) {
        if (Policy.FUNCTION == null) return true;
        try {
            return Policy.FUNCTION.get(signature) == Policy.DEFAULT_2D;
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read the generator capacity policy", failure);
        }
    }

    private static final class Policy {
        static final Field FUNCTION;
        static final Object DEFAULT_2D;

        static {
            Field function;
            try {
                function = BufferSignature.class.getField("capacityFunction");
            } catch (NoSuchFieldException fixedPolicy) {
                function = null;
            }
            FUNCTION = function;
            try {
                DEFAULT_2D = FUNCTION == null
                        ? null
                        : FUNCTION.getType().getField("DEFAULT_2D").get(null);
            } catch (ReflectiveOperationException failure) {
                throw new ExceptionInInitializerError(failure);
            }
        }
    }

    public static int cappedCapacity(int capacity, Bounds3i bounds, boolean biome) {
        int maxMiB = EarlyOptions.GENERATOR_BUFFER_MAX_MIB.get();
        int biomePercent = EarlyOptions.GENERATOR_BUFFER_BIOME_PERCENT.get();
        long extra;
        if (maxMiB <= 0) {
            extra = MAX_CAPACITY;
        } else if (biomePercent < 0 || biomePercent > 100) {
            extra = maxMiB * MIB / (BIOME_CONTAINER_BYTES + DISTANCE_CONTAINER_BYTES);
        } else {
            long biomeBytes = maxMiB * MIB * biomePercent / 100;
            extra = biome ? biomeBytes / BIOME_CONTAINER_BYTES : (maxMiB * MIB - biomeBytes) / DISTANCE_CONTAINER_BYTES;
        }
        return capacity(capacity, bounds, extra);
    }

    private static int capacity(int capacity, Bounds3i bounds, long maxExtra) {
        long reachX = (long) bounds.max.x - bounds.min.x;
        long reachZ = (long) bounds.max.z - bounds.min.z;
        if (reachX <= 0 || reachZ <= 0) return capacity;
        if (PatchCounters.ENABLED) PatchCounters.GENERATOR_BUFFER_CAPACITY.countReached();
        if (capacity >= MAX_CAPACITY) return capacity;
        int radius = Math.clamp(EarlyOptions.GENERATOR_BUFFER_RADIUS.get(), 1, MAX_RADIUS);
        int side = (2 * radius + 1) * CONTAINERS_PER_CHUNK;
        long width = Math.min(MAX_CAPACITY, side + reachX - 1);
        long depth = Math.min(MAX_CAPACITY, side + reachZ - 1);
        int kept = (int) Math.min(Math.min(MAX_CAPACITY, width * depth), capacity + maxExtra);
        if (kept <= capacity) return capacity;
        if (PatchCounters.ENABLED) PatchCounters.GENERATOR_BUFFER_CAPACITY.countEffect();
        return kept;
    }
}
