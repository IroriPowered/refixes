package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.SaveInterval;
import com.hypixel.hytale.builtin.blocktick.system.ChunkBlockTickSystem;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkBlockTickSystem.Ticking.class)
public class MixinBlockTickSaveInterval {

    @Redirect(
            method =
                    "tick(Lcom/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection;Lcom/hypixel/hytale/server/core/universe/world/chunk/section/BlockSection;Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/component/CommandBuffer;)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/universe/world/chunk/section/ChunkSection;markNeedsSaving()V"),
            require = 1,
            allow = 1)
    private static void refixes$coalesceBlockTickChange(ChunkSection section) {
        ((SaveInterval) section).refixes$markBackgroundChange();
    }
}
