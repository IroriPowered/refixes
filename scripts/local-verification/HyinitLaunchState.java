package local.hyinit.verify;

import cc.irori.hyinit.LoaderDiagnostics;
import cc.irori.hyinit.mixin.MixinConditions;
import cc.irori.hyinit.util.VersionRange;
import cc.irori.refixes.version.HytaleVersions;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

public final class HyinitLaunchState {

    private HyinitLaunchState() {}

    public static void prime() {
        String running = HytaleVersions.running();
        launchedOn(running);
        MixinConditions.Guard guard = MixinConditions.hytale(parse(running));
        LoaderDiagnostics.WRITER.setAppliedMixins(mixin -> {
            String resource = mixin.replace('.', '/') + ".class";
            try (InputStream input = HyinitLaunchState.class.getClassLoader().getResourceAsStream(resource)) {
                if (input == null) return true;
                ClassNode node = new ClassNode();
                new ClassReader(input.readAllBytes()).accept(node, ClassReader.SKIP_CODE);
                return guard.passes(node.invisibleAnnotations, node.visibleAnnotations);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
    }

    public static void launchedOn(String hytaleVersion) {
        LoaderDiagnostics.WRITER.setHytaleVersion(hytaleVersion);
    }

    private static VersionRange.Version parse(String version) {
        try {
            return version == null ? null : VersionRange.Version.parse(version);
        } catch (IllegalArgumentException unreadable) {
            return null;
        }
    }
}
