package cc.irori.refixes.early;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.reflect.AccessFlag;

final class GeneratorCapacityApi {
    private static final String GENERATOR = "com/hypixel/hytale/builtin/hytalegenerator/";
    private static final String BUILDER = GENERATOR + "engine/chunkgenerator/StagedChunkGenerator$Builder";
    private static final String SIGNATURE = GENERATOR + "engine/bufferbank/buffertype/BufferSignature";
    private static final String FUNCTION = SIGNATURE + "$CapacityFunction";
    private static final String BOUNDS = "L" + GENERATOR + "bounds/Bounds3i;";
    private static final String TYPE = "L" + SIGNATURE + "$Type;";

    private GeneratorCapacityApi() {}

    static boolean compatible() {
        try {
            ClassModel builder = read(BUILDER);
            ClassModel signature = read(SIGNATURE);
            if (!hasHook(builder) || !publicField(signature, "type", TYPE, false)) return false;

            if (signature.fields().stream().noneMatch(f -> f.fieldName().equalsString("capacityFunction"))) {
                return builder.methods().stream()
                        .anyMatch(m -> m.methodName().equalsString("calculateCapacityFromBounds")
                                && m.flags().has(AccessFlag.STATIC)
                                && m.methodType().equalsString("(" + BOUNDS + "DDD" + TYPE + ")I"));
            }
            ClassModel policy = read(FUNCTION);
            return publicField(signature, "capacityFunction", "L" + FUNCTION + ";", false)
                    && publicField(policy, "DEFAULT_2D", "L" + FUNCTION + ";", true)
                    && policy.methods().stream()
                            .anyMatch(m -> m.methodName().equalsString("calculateCapacityFromBounds")
                                    && !m.flags().has(AccessFlag.STATIC)
                                    && m.methodType().equalsString("(" + BOUNDS + "DDD)I"));
        } catch (IOException | IllegalArgumentException | SecurityException unavailable) {
            return false;
        }
    }

    private static boolean hasHook(ClassModel builder) {
        if (builder.fields().stream()
                .noneMatch(f -> f.fieldName().equalsString("stages")
                        && !f.flags().has(AccessFlag.STATIC)
                        && f.fieldType().equalsString("Ljava/util/List;"))) return false;
        int returns = 0;
        for (var method : builder.methods()) {
            if (!method.methodName().equalsString("resolveBufferCapacity")) continue;
            if (method.flags().has(AccessFlag.STATIC)
                    || !method.methodType().equalsString("(L" + SIGNATURE + ";[" + BOUNDS + ")I")
                    || method.code().isEmpty()) return false;
            for (var element : method.code().get()) {
                if (element instanceof ReturnInstruction ret && ret.opcode() == Opcode.IRETURN) returns++;
            }
        }
        return returns == 2;
    }

    private static boolean publicField(ClassModel owner, String name, String descriptor, boolean isStatic) {
        return owner.flags().has(AccessFlag.PUBLIC)
                && owner.fields().stream()
                        .anyMatch(f -> f.fieldName().equalsString(name)
                                && f.fieldType().equalsString(descriptor)
                                && f.flags().has(AccessFlag.PUBLIC)
                                && f.flags().has(AccessFlag.STATIC) == isStatic);
    }

    private static ClassModel read(String name) throws IOException {
        try (var input = GeneratorCapacityApi.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (input == null) throw new FileNotFoundException(name);
            return ClassFile.of().parse(input.readAllBytes());
        }
    }
}
