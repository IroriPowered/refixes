package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import cc.irori.refixes.early.util.EmptyBlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@IfHytale("<0.9.0-0")
@Mixin(targets = "com.hypixel.hytale.server.core.util.TargetUtil$TargetBufferLocation")
public abstract class MixinTargetMissingSectionLocation {

    @Shadow
    public BlockSection currentBlockSection;

    @Inject(method = "updateChunk", at = @At("RETURN"), require = 1)
    private void refixes$readMissingSectionAsEmpty(int blockX, int blockY, int blockZ, CallbackInfo ci) {
        if (currentBlockSection == null) currentBlockSection = EmptyBlockSection.INSTANCE;
    }
}
