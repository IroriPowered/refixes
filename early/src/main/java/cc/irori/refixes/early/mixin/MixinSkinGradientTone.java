package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.server.core.cosmetics.CosmeticRegistry;
import com.hypixel.hytale.server.core.cosmetics.CosmeticsModule;
import com.hypixel.hytale.server.core.cosmetics.PlayerSkinPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@IfHytale("<0.9.0-0")
@Mixin(CosmeticsModule.class)
public abstract class MixinSkinGradientTone {

    @Shadow
    private CosmeticRegistry registry;

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 isValidTexture: a part without textures or a missing gradient set is not valid.
     */
    @Overwrite
    private boolean isValidTexture(PlayerSkinPart part, String variantId, String textureId) {
        if (part.getGradientSet() != null) {
            var gradientSet = registry.getGradientSets().get(part.getGradientSet());
            if (gradientSet != null && gradientSet.getGradients().containsKey(textureId)) return true;
        }

        var textures =
                part.getVariants() != null ? part.getVariants().get(variantId).getTextures() : part.getTextures();
        return textures != null && textures.containsKey(textureId);
    }
}
