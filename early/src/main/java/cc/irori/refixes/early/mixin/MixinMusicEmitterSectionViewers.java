package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.builtin.audio.systems.MusicEmitterSystems;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.packets.world.SetBlockMusicEmitter;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(MusicEmitterSystems.class)
public abstract class MixinMusicEmitterSectionViewers {

    @WrapOperation(
            method = "pushToViewers",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/modules/entity/player/ChunkTracker;isLoaded(Lcom/hypixel/hytale/server/core/universe/world/storage/ChunkGrid;J)Z"),
            require = 1,
            allow = 1)
    private static boolean refixes$sectionLoaded(
            ChunkTracker tracker,
            ChunkGrid grid,
            long chunkIndex,
            Operation<Boolean> original,
            @Local(argsOnly = true) SetBlockMusicEmitter packet) {
        return tracker.isLoaded(
                grid,
                ChunkUtil.chunkCoordinate(packet.position.x),
                ChunkUtil.chunkCoordinate(packet.position.y),
                ChunkUtil.chunkCoordinate(packet.position.z));
    }
}
