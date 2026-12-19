package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.duck.AdaptivePing;
import cc.irori.refixes.early.duck.AdaptiveTracker;
import cc.irori.refixes.early.duck.AdaptiveWorld;
import cc.irori.refixes.early.util.AdaptiveStream;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.protocol.packets.connection.PongType;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkTracker.class)
public abstract class MixinAdaptiveTracker implements AdaptiveTracker {
    @Shadow
    private boolean maxSectionsPerTickSet;

    @Unique
    private boolean refixes$excluded;

    @Unique
    private AdaptiveStream refixes$stream;

    @Override
    public AdaptiveStream refixes$adaptiveStream() {
        return refixes$stream;
    }

    @Inject(method = "tick", at = @At("HEAD"), require = 1, allow = 1)
    private void refixes$paceChunks(
            Player player,
            PlayerRef playerRef,
            TransformComponent transform,
            float dt,
            CommandBuffer<EntityStore> commandBuffer,
            CallbackInfo ci) {
        ChunkTracker tracker = (ChunkTracker) (Object) this;
        if (refixes$excluded || !tracker.isReadyForChunks()) return;
        AdaptiveWorld world = (AdaptiveWorld) commandBuffer.getExternalData().getWorld();
        int worldLimit = world.refixes$adaptiveWorldLimit();
        if (worldLimit == 0) return;
        PacketHandler handler = playerRef.getPacketHandler();
        if (refixes$stream == null) {
            var bounds = EarlyOptions.adaptiveBounds();
            if (bounds == null) return;
            if (maxSectionsPerTickSet || handler.isLocalConnection() || handler.isLANConnection()) {
                refixes$excluded = true;
                return;
            }
            refixes$stream = new AdaptiveStream(bounds);
        }
        AdaptivePing ping = (AdaptivePing) handler.getPingInfo(PongType.Tick);
        refixes$stream.tick(tracker, handler, worldLimit, ping.refixes$clientPressureUntilNs(), maxSectionsPerTickSet);
    }
}
