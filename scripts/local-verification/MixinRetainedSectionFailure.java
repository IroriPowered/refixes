package local.hyinit.verify.mixin;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import local.hyinit.verify.RetainedColumnReloadRegression;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Store.class)
public abstract class MixinRetainedSectionFailure {
    @Inject(
            method = "addEntity(Lcom/hypixel/hytale/component/Holder;Lcom/hypixel/hytale/component/Ref;"
                    + "Lcom/hypixel/hytale/component/AddReason;Lcom/hypixel/hytale/component/Ref;)Lcom/hypixel/hytale/component/Ref;",
            at = @At("HEAD"),
            require = 1,
            allow = 1)
    private void localVerify$beforeSectionAdd(Holder<ChunkStore> holder, Ref<?> ref, AddReason reason,
            Ref<?> parent, CallbackInfoReturnable<Ref<?>> cir) {
        RetainedColumnReloadRegression.beforeSectionAdd((Store<?>) (Object) this, holder, reason);
    }
}
