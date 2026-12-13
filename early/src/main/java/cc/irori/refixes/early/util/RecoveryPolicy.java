package cc.irori.refixes.early.util;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

public final class RecoveryPolicy {
    private static final String PREFIX = "block-section-";
    private static final int HASH_LENGTH = 64;

    private RecoveryPolicy() {}

    public static Path quarantineThen(byte[] originalBytes, Path directory, Runnable recovery) throws IOException {
        Files.createDirectories(directory);
        Path temporary = null;
        Path quarantined = directory.resolve(PREFIX + sha256(originalBytes) + "-" + UUID.randomUUID() + ".bin");
        try {
            temporary = Files.createTempFile(directory, PREFIX, ".tmp");
            try (FileChannel output = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(originalBytes);
                while (buffer.hasRemaining()) output.write(buffer);
                output.force(true);
            }
            Files.move(temporary, quarantined, StandardCopyOption.ATOMIC_MOVE);
            temporary = null;
        } catch (IOException | RuntimeException | Error failure) {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            }
            throw failure;
        }
        recovery.run();
        return quarantined;
    }

    public static Path label(Path quarantined, String world, int x, int y, int z) throws IOException {
        String hash = quarantined.getFileName().toString().substring(PREFIX.length(), PREFIX.length() + HASH_LENGTH);
        Path labelled = quarantined.resolveSibling(
                PREFIX + world.replaceAll("[^A-Za-z0-9._-]", "_") + "-" + x + "." + y + "." + z + "-" + hash + ".bin");
        if (Files.exists(labelled, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(labelled, LinkOption.NOFOLLOW_LINKS)
                    || Files.mismatch(labelled, quarantined) != -1) {
                return quarantined;
            }
            Files.delete(quarantined);
            return labelled;
        }
        return Files.move(quarantined, labelled, StandardCopyOption.ATOMIC_MOVE);
    }

    public static Path blockSectionQuarantineDirectory() {
        return Path.of("mods", "IroriPowered_Refixes", "quarantine", "block-sections");
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java platform", e);
        }
    }
}
