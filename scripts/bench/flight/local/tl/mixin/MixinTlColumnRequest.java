package local.tl.mixin;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.concurrent.CompletableFuture;
import local.tl.Gen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkGrid.class)
public abstract class MixinTlColumnRequest {
    @Inject(method = "getChunkReferenceAsync(JI)Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"), require = 1)
    private void tl$req(long index, int flags, CallbackInfoReturnable<CompletableFuture<Ref<ChunkStore>>> cir) {
        if (((ChunkGrid) (Object) this).getChunkReference(index) == null) Gen.request(flags);
    }
}
