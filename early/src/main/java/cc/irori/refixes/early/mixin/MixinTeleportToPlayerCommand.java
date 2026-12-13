package cc.irori.refixes.early.mixin;

import com.hypixel.hytale.builtin.teleport.commands.teleport.variant.TeleportToPlayerCommand;
import com.hypixel.hytale.builtin.teleport.components.TeleportHistory;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.universe.world.World;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TeleportToPlayerCommand.class)
public class MixinTeleportToPlayerCommand {

    @WrapOperation(
            method =
                    "execute(Lcom/hypixel/hytale/server/core/command/system/CommandContext;Lcom/hypixel/hytale/component/Store;Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/core/universe/PlayerRef;Lcom/hypixel/hytale/server/core/universe/world/World;)V ->{2} Ljava/lang/Runnable;run()V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/component/Store;ensureAndGetComponent(Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/component/ComponentType;)Lcom/hypixel/hytale/component/Component;"))
    private static Component refixes$safeEnsureHistory(
            Store<?> store, Ref<?> ref, ComponentType<?, ?> type, Operation<Component> original) {
        if (!ref.isValid()) {
            return null;
        }
        return original.call(store, ref, type);
    }

    @WrapWithCondition(
            method =
                    "execute(Lcom/hypixel/hytale/server/core/command/system/CommandContext;Lcom/hypixel/hytale/component/Store;Lcom/hypixel/hytale/component/Ref;Lcom/hypixel/hytale/server/core/universe/PlayerRef;Lcom/hypixel/hytale/server/core/universe/world/World;)V ->{2} Ljava/lang/Runnable;run()V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/builtin/teleport/components/TeleportHistory;append(Lcom/hypixel/hytale/server/core/universe/world/World;Lorg/joml/Vector3d;Lcom/hypixel/hytale/math/vector/Rotation3f;Ljava/lang/String;)V"))
    private static boolean refixes$safeAppendHistory(
            TeleportHistory instance, World world, Vector3d pos, Rotation3f rotation, String reason) {
        return instance != null;
    }
}
