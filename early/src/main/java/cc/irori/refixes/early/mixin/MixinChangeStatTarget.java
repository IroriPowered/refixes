package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.ChangeStatBaseInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.ChangeStatInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.util.AbilityCastUtil;
import javax.annotation.Nonnull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@IfHytale("<0.9.0-0")
@Mixin(ChangeStatInteraction.class)
public abstract class MixinChangeStatTarget extends ChangeStatBaseInteraction {

    @Shadow
    protected boolean useAbilityCost;

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 firstRun: resolve the Entity target before changing stats.
     */
    @Overwrite
    protected void firstRun(
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {
        var commandBuffer = context.getCommandBuffer();
        var ref = context.getEntity();
        var targetRef = useAbilityCost ? ref : entityTarget.getEntity(context, ref);
        if (targetRef == null || !targetRef.isValid()) return;

        var entityStatMapComponent = commandBuffer.getComponent(targetRef, EntityStatMap.getComponentType());
        if (entityStatMapComponent == null) return;

        var effectiveStats = entityStats;
        if (useAbilityCost) {
            effectiveStats = AbilityCastUtil.resolveCostMap(context, true);
        }
        if (effectiveStats == null) return;

        var predictable = targetRef.equals(context.getOwningEntity())
                ? EntityStatMap.Predictable.SELF
                : EntityStatMap.Predictable.ALL;
        entityStatMapComponent.processStatChanges(predictable, effectiveStats, valueType, changeStatBehaviour);
    }
}
