package cc.irori.refixes.early.mixin;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.ComponentUpdate;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageSystems;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Fixes "Entity is not visible!" when combat text is queued for an entity the attacker cannot see,
// for example after a long range hit. The client has no entity to draw the text on, so it is dropped.
@Mixin(DamageSystems.EntityUIEvents.class)
public class MixinCombatTextVisibility {

    @WrapOperation(
            method = "queueUpdateFor",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/modules/entity/tracker/EntityTrackerSystems$EntityViewer;queueUpdate(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/protocol/ComponentUpdate;)V"),
            require = 1,
            allow = 1)
    private static void refixes$skipInvisibleCombatText(
            EntityTrackerSystems.EntityViewer viewer,
            Ref<EntityStore> ref,
            ComponentUpdate update,
            Operation<Void> original) {
        if (viewer.visible.contains(ref)) original.call(viewer, ref, update);
    }
}
