package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.QuicInitialCongestionWindow;
import cc.irori.refixes.early.util.Logs;
import cc.irori.refixes.early.util.QuicheCalls;
import com.hypixel.hytale.lib.quiche.QuicheListener;
import java.lang.foreign.MemorySegment;
import java.util.concurrent.atomic.AtomicBoolean;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(QuicheListener.class)
public abstract class MixinQuicheListenerCongestionWindow {

    @Unique
    private static final AtomicBoolean refixes$logged = new AtomicBoolean();

    @Inject(method = "applyTransportConfig", at = @At("TAIL"))
    private static void refixes$setInitialCongestionWindow(MemorySegment config, CallbackInfo ci) {
        long packets = EarlyOptions.quicInitialCongestionWindowPackets();
        if (packets > 0L) QuicheCalls.configSetInitialCongestionWindowPackets(config, packets);
        if (!refixes$logged.compareAndSet(false, true)) return;
        if (packets > 0L) {
            Logs.logger()
                    .atInfo()
                    .log(
                            "%s=%d: new QUIC connections start with a %d packet congestion window",
                            QuicInitialCongestionWindow.KEY, packets, packets);
        } else {
            Logs.logger()
                    .atInfo()
                    .log(
                            "%s=0: new QUIC connections keep quiche's default initial congestion window",
                            QuicInitialCongestionWindow.KEY);
        }
    }
}
