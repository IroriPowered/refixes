package cc.irori.refixes.early.mixin;

import com.hypixel.hytale.server.core.universe.world.storage.component.ChunkSavingSystems;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkSavingSystems.Data.class)
public class MixinChunkSaveConcurrency {

    @Unique
    private static final int REFIXES$MAX_IN_FLIGHT_SAVES = 64;

    @ModifyExpressionValue(
            method = {"<init>()V", "<init>(F)V"},
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/storage/component/ChunkSavingSystems$Data;DEFAULT_MAX_IN_FLIGHT_SAVES:I",
                            opcode = 178),
            require = 2,
            allow = 2)
    private int refixes$moreSavesInFlight(int vanilla) {
        return Math.max(vanilla, REFIXES$MAX_IN_FLIGHT_SAVES);
    }
}
