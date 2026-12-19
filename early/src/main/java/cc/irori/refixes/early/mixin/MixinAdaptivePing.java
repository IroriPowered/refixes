package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.AdaptivePing;
import com.hypixel.hytale.protocol.packets.connection.Pong;
import com.hypixel.hytale.protocol.packets.connection.PongType;
import com.hypixel.hytale.server.core.io.PacketHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketHandler.PingInfo.class)
public abstract class MixinAdaptivePing implements AdaptivePing {
    @Unique
    private volatile long refixes$clientPressureUntilNs;

    @Override
    public long refixes$clientPressureUntilNs() {
        return refixes$clientPressureUntilNs;
    }

    @Inject(method = "handlePacket", at = @At("RETURN"), require = 1, allow = 1)
    private void refixes$recordClientPressure(Pong packet, CallbackInfo ci) {
        if (packet.type != PongType.Tick) return;
        refixes$clientPressureUntilNs = packet.packetQueueSize >= 128 ? System.nanoTime() + 1_500_000_000L : 0L;
    }
}
