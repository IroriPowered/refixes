package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.RetiredWorlds;
import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(InstancesPlugin.class)
public abstract class MixinInstanceWorldReuse {

    @WrapMethod(
            method =
                    "copyAndLoadInstance(Ljava/lang/String;Ljava/nio/file/Path;Ljava/lang/String;Lcom/hypixel/hytale/server/core/universe/world/WorldConfig;)Ljava/util/concurrent/CompletableFuture;")
    private CompletableFuture<World> refixes$copyAfterPreviousGeneration(
            String name,
            Path assetPath,
            String worldKey,
            WorldConfig config,
            Operation<CompletableFuture<World>> original) {
        return RetiredWorlds.afterRelease(
                worldKey,
                Universe.get().validateWorldPath(worldKey),
                () -> original.call(name, assetPath, worldKey, config));
    }
}
