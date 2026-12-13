package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.IncidentCounters;
import cc.irori.refixes.early.util.Logs;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.movement.Steering;
import com.hypixel.hytale.server.npc.movement.controllers.MotionControllerBase;
import com.hypixel.hytale.server.npc.role.Role;
import java.util.concurrent.TimeUnit;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MotionControllerBase.class)
public class MixinMotionControllerBase {

    @Unique
    private static final HytaleLogger refixes$LOGGER = Logs.logger();

    @Shadow
    protected Vector3d translation;

    @Inject(
            method = "steer0",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/npc/movement/controllers/MotionControllerBase;executeMove(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/npc/role/Role;DLorg/joml/Vector3d;Lcom/hypixel/hytale/component/ComponentAccessor;)D"))
    private void refixes$guardNaNTranslation(
            Ref<EntityStore> ref,
            Role role,
            Steering bodySteering,
            Steering headSteering,
            double interval,
            ComponentAccessor<EntityStore> componentAccessor,
            CallbackInfoReturnable<Double> cir) {
        if (!Double.isFinite(translation.x) || !Double.isFinite(translation.y) || !Double.isFinite(translation.z)) {
            IncidentCounters.NPC_MOVES_RESET.increment();
            refixes$LOGGER.atWarning().atMostEvery(1, TimeUnit.MINUTES).log(
                    "An NPC with role %s in world %s tried to move by an invalid amount of %s. It stays in place"
                            + " this tick. If this repeats, check that role's movement settings or the mod that"
                            + " moves it.",
                    role.getRoleName(),
                    componentAccessor.getExternalData().getWorld().getName(),
                    translation);
            translation.set(0.0);
        }
    }
}
