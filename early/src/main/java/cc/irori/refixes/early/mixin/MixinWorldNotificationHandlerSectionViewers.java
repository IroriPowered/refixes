package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.BlockParticleEvent;
import com.hypixel.hytale.protocol.Position;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.world.SpawnBlockParticleSystem;
import com.hypixel.hytale.protocol.packets.world.SpawnFluidParticleSystem;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldNotificationHandler;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import javax.annotation.Nonnull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@IfHytale("<0.9.0-0")
@Mixin(WorldNotificationHandler.class)
public abstract class MixinWorldNotificationHandlerSectionViewers {

    @Shadow
    @Final
    @Nonnull
    private World world;

    @Shadow
    public abstract SpawnBlockParticleSystem getBlockParticlePacket(
            double x, double y, double z, int id, @Nonnull BlockParticleEvent particleType);

    @Shadow
    public abstract SpawnBlockParticleSystem getBlockParticlePacket(
            @Nonnull ChunkGrid chunkGrid,
            double x,
            double y,
            double z,
            int id,
            @Nonnull BlockParticleEvent particleType);

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 fix: the viewer must have the section loaded.
     */
    @Overwrite
    public void sendBlockParticle(
            final double x,
            final double y,
            final double z,
            final int id,
            @Nonnull final BlockParticleEvent particleType) {
        refixes$sendIfSectionLoaded(world.getChunkStore(), getBlockParticlePacket(x, y, z, id, particleType), x, y, z);
    }

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 fix: the viewer must have the section loaded.
     */
    @Overwrite
    public void sendBlockParticle(
            @Nonnull final ChunkGrid chunkGrid,
            final double x,
            final double y,
            final double z,
            final int id,
            @Nonnull final BlockParticleEvent particleType) {
        refixes$sendIfSectionLoaded(chunkGrid, getBlockParticlePacket(chunkGrid, x, y, z, id, particleType), x, y, z);
    }

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 fix: the viewer must have the section loaded.
     */
    @Overwrite
    public void sendBlockParticle(
            @Nonnull final PlayerRef playerRef,
            final double x,
            final double y,
            final double z,
            final int id,
            @Nonnull final BlockParticleEvent particleType) {
        if (playerRef
                .getChunkTracker()
                .isLoaded(ChunkUtil.chunkCoordinate(x), ChunkUtil.chunkCoordinate(y), ChunkUtil.chunkCoordinate(z))) {
            playerRef.getPacketHandler().write(getBlockParticlePacket(x, y, z, id, particleType));
        }
    }

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 fix: the viewer must have the section loaded.
     */
    @Overwrite
    public void sendFluidParticle(
            final double x,
            final double y,
            final double z,
            final int fluidId,
            @Nonnull final BlockParticleEvent particleType) {
        refixes$sendIfSectionLoaded(
                world.getChunkStore(),
                new SpawnFluidParticleSystem(fluidId, particleType, new Position(x, y, z)),
                x,
                y,
                z);
    }

    @Unique
    private void refixes$sendIfSectionLoaded(
            @Nonnull ChunkGrid chunkGrid, @Nonnull ToClientPacket packet, double x, double y, double z) {
        int sectionX = ChunkUtil.chunkCoordinate(x);
        int sectionY = ChunkUtil.chunkCoordinate(y);
        int sectionZ = ChunkUtil.chunkCoordinate(z);
        for (PlayerRef playerRef : world.getPlayerRefs()) {
            if (playerRef.getChunkTracker().isLoaded(chunkGrid, sectionX, sectionY, sectionZ)) {
                playerRef.getPacketHandler().write(packet);
            }
        }
    }
}
