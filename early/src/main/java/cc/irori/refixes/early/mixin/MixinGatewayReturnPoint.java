package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.builtin.portals.ui.PortalDeviceSummonPage;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.joml.Vector3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(PortalDeviceSummonPage.class)
public abstract class MixinGatewayReturnPoint {

    @WrapOperation(
            method = "summon",
            at = @At(value = "NEW", target = "(DDD)Lcom/hypixel/hytale/math/vector/Transform;"),
            require = 1,
            allow = 1)
    private static Transform refixes$returnToDevice(
            double x,
            double y,
            double z,
            Operation<Transform> original,
            @Local(argsOnly = true, ordinal = 1) Ref<ChunkStore> blockRef) {
        BlockModule.BlockStateInfo block =
                blockRef.getStore().getComponent(blockRef, BlockModule.BlockStateInfo.getComponentType());
        Vector3i device = new Vector3i();
        block.fillWorldPos(device);
        return original.call(device.x + 0.5, y, device.z + 0.5);
    }
}
