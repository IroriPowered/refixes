package cc.irori.refixes.early;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

final class EnvironmentScratchSites {
    private static final String SCRATCH = "cc/irori/refixes/early/util/SectionScratch";
    private static final String SECTIONS = "com/hypixel/hytale/server/core/universe/world/chunk/section/";
    private static final String SERIALIZE = "(Lcom/hypixel/hytale/codec/ExtraInfo;)[B";

    private EnvironmentScratchSites() {}

    static boolean compatible() {
        try {
            return sites(read(SECTIONS + "EnvironmentSection")) != null
                    && tickClones(read(SECTIONS + "BlockSection")) == 1;
        } catch (IOException | RuntimeException unavailable) {
            return false;
        }
    }

    static void apply(ClassNode target) {
        List<IntInsnNode> sites = sites(target);
        if (sites == null) {
            System.out.println("[Refixes] EnvironmentSection.serialize changed before Refixes could apply "
                    + "Mixins.Optimizations.SectionSerializationScratch, so environment sections keep "
                    + "Hytale's own arrays.");
            return;
        }
        MethodNode method = serialize(target);
        method.instructions.set(sites.get(1), allocation("table", "(I)[C"));
        method.instructions.set(sites.get(2), allocation("refs", "(I)[S"));
        method.instructions.set(sites.get(3), allocation("unique", "(I)[C"));
        method.instructions.set(sites.get(4), allocation("packed", "(I)[I"));
    }

    private static List<IntInsnNode> sites(ClassNode target) {
        MethodNode method = serialize(target);
        if (method == null) return null;
        List<IntInsnNode> sites = new ArrayList<>();
        for (var instruction : method.instructions) {
            if (instruction.getOpcode() == Opcodes.NEWARRAY) sites.add((IntInsnNode) instruction);
        }
        if (sites.size() != 5
                || !stored(sites.get(0), Opcodes.T_INT, 3)
                || !stored(sites.get(1), Opcodes.T_CHAR, 9)
                || !stored(sites.get(2), Opcodes.T_SHORT, 10)
                || !stored(sites.get(3), Opcodes.T_CHAR, 11)
                || !stored(sites.get(4), Opcodes.T_INT, 16)) return null;
        return sites;
    }

    private static int tickClones(ClassNode target) {
        MethodNode method = serialize(target);
        if (method == null) return -1;
        int clones = 0;
        for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call
                    && call.owner.equals("java/util/BitSet")
                    && call.name.equals("clone")
                    && call.desc.equals("()Ljava/lang/Object;")) clones++;
        }
        return clones;
    }

    private static MethodNode serialize(ClassNode target) {
        return target.methods.stream()
                .filter(m -> m.name.equals("serialize") && m.desc.equals(SERIALIZE))
                .findFirst()
                .orElse(null);
    }

    private static boolean stored(IntInsnNode array, int type, int slot) {
        return array.operand == type
                && array.getNext() instanceof VarInsnNode store
                && store.getOpcode() == Opcodes.ASTORE
                && store.var == slot;
    }

    private static MethodInsnNode allocation(String method, String descriptor) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, SCRATCH, method, descriptor, false);
    }

    private static ClassNode read(String name) throws IOException {
        try (InputStream input = EnvironmentScratchSites.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (input == null) throw new FileNotFoundException(name);
            ClassNode node = new ClassNode();
            new ClassReader(input).accept(node, 0);
            return node;
        }
    }
}
