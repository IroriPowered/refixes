package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.RetiredWorlds;
import com.hypixel.hytale.builtin.creativehub.CreativeHubPlugin;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(CreativeHubPlugin.class)
public abstract class MixinCreativeHubWorldReuse {

    @WrapMethod(
            method =
                    "spawnPermanentWorldFromTemplate(Ljava/lang/String;Ljava/lang/String;Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;")
    private CompletableFuture<World> refixes$spawnAfterPreviousGeneration(
            String instanceAssetName,
            String permanentWorldName,
            Consumer<WorldConfig> configCustomizer,
            Operation<CompletableFuture<World>> original) {
        return RetiredWorlds.afterRelease(
                permanentWorldName,
                Universe.get().validateWorldPath(permanentWorldName),
                () -> original.call(instanceAssetName, permanentWorldName, configCustomizer));
    }
}
