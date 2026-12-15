package cc.irori.refixes.early.mixin;

import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.EnvironmentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.lang.ref.SoftReference;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({BlockSection.class, FluidSection.class, EnvironmentSection.class})
public abstract class MixinSectionPacketCacheRelease {
    @ModifyExpressionValue(
            method = {"getCachedChunkPacket", "getCachedPacket"},
            at = @At(value = "NEW", target = "java/lang/ref/SoftReference"),
            require = 1,
            allow = 1)
    private SoftReference<CompletableFuture<?>> refixes$releasePacket(SoftReference<CompletableFuture<?>> reference) {
        reference.get().whenComplete((packet, failure) -> reference.clear());
        return reference;
    }
}
