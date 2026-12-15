package cc.irori.refixes.service;

import cc.irori.refixes.util.Logs;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.HytaleServerConfig;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.TimeUnit;

final class ViewRadiusRecovery {
    private static final HytaleLogger LOGGER = Logs.logger();
    private static final Path FILE = Path.of("mods", "IroriPowered_Refixes", "viewradius-restore");

    private ViewRadiusRecovery() {}

    static boolean prepare(int original, int current, int target) {
        if (original > HytaleServerConfig.MAX_VIEW_RADIUS_LIMIT || target < 1 || target >= original) return false;
        return write(original, target, current);
    }

    static boolean settle(HytaleServerConfig config, int original, int applied) {
        if (!save(config)) return false;
        if (applied != original) return write(original, applied, applied);
        discard();
        return true;
    }

    static void restore(HytaleServerConfig config) {
        try {
            String[] fields = Files.readString(FILE).trim().split("\\s+");
            int original = Integer.parseInt(fields[0]);
            if (original < 1 || original > HytaleServerConfig.MAX_VIEW_RADIUS_LIMIT) {
                throw new IllegalArgumentException("Saved max view radius is outside server limits");
            }
            if (fields.length == 1) {
                int current;
                synchronized (config) {
                    current = config.getMaxViewRadius();
                }
                if (current != original) {
                    LOGGER.atWarning().log(
                            "Legacy viewradius-restore lists %d without a last applied value. Keeping MaxViewRadius %d; check it manually",
                            original, current);
                }
                discard();
                return;
            }
            if (fields.length != 3) throw new IllegalArgumentException("Invalid viewradius-restore record");
            int applied = Integer.parseInt(fields[1]);
            int previous = Integer.parseInt(fields[2]);
            if (applied <= 0 || applied >= original || previous <= 0 || previous > original) {
                throw new IllegalArgumentException("Invalid saved max view radius reduction");
            }
            boolean restore;
            synchronized (config) {
                int current = config.getMaxViewRadius();
                restore = current != original
                        && (current == applied || current == previous)
                        && PerPlayerHotRadiusService.memoryViewRadiusRevision(config) <= 0;
                if (restore) config.setMaxViewRadius(original);
            }
            if (restore) settle(config, original, original);
            else discard();
        } catch (NoSuchFileException absent) {
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.atWarning().withCause(e).log("Cannot read viewradius-restore; leaving MaxViewRadius unchanged");
        }
    }

    private static boolean save(HytaleServerConfig config) {
        try {
            HytaleServerConfig.save(config).get(10, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            LOGGER.atWarning().log("Interrupted saving MaxViewRadius; keeping viewradius-restore");
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException | RuntimeException e) {
            LOGGER.atWarning().withCause(e).log("Failed to save MaxViewRadius; keeping viewradius-restore");
        }
        return false;
    }

    private static boolean write(int original, int applied, int previous) {
        try {
            Path directory = Files.createDirectories(FILE.getParent());
            Path temporary = Files.createTempFile(directory, "viewradius-", ".tmp");
            try {
                Files.writeString(
                        temporary,
                        original + " " + applied + " " + previous,
                        StandardOpenOption.WRITE,
                        StandardOpenOption.SYNC);
                Files.move(temporary, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                forceDirectory(directory);
                return true;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException | UnsupportedOperationException e) {
            LOGGER.atWarning().atMostEvery(1, TimeUnit.MINUTES).withCause(e).log(
                    "Cannot persist viewradius-restore for MaxViewRadius %d -> %d", original, applied);
            return false;
        }
    }

    static void discard() {
        try {
            if (Files.deleteIfExists(FILE)) forceDirectory(FILE.getParent());
        } catch (IOException e) {
            LOGGER.atWarning().withCause(e).log("Failed to remove viewradius-restore; check MaxViewRadius on restart");
        }
    }

    private static void forceDirectory(Path directory) throws IOException {
        if (java.io.File.separatorChar == '\\') return;
        try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
            channel.force(true);
        }
    }
}
