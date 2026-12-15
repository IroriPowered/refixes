package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.GeneratorAllocations;
import com.hypixel.hytale.builtin.hytalegenerator.engine.bufferbank.containers.CountedPixelContainer;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CountedPixelContainer.class)
public abstract class MixinCountedPixelContainerSingleton {

    @Unique
    private List<Object> refixes$singleton;

    @Redirect(
            method = "getUniqueEntries",
            at = @At(value = "INVOKE", target = "Ljava/util/List;of(Ljava/lang/Object;)Ljava/util/List;"),
            require = 1,
            allow = 1)
    private List<Object> refixes$reuseSingleton(Object value) {
        List<Object> list = GeneratorAllocations.singleton(refixes$singleton, value);
        refixes$singleton = list;
        return list;
    }
}
