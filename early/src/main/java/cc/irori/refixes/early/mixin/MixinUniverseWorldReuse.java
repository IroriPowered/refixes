package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.RetiredWorlds;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Universe.class)
public abstract class MixinUniverseWorldReuse {

    @WrapMethod(
            method =
                    "addWorld(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/util/concurrent/CompletableFuture;")
    private CompletableFuture<World> refixes$addAfterPreviousGeneration(
            String name, String generatorType, String chunkStorageType, Operation<CompletableFuture<World>> original) {
        return RetiredWorlds.afterRelease(
                name,
                ((Universe) (Object) this).validateWorldPath(name),
                () -> original.call(name, generatorType, chunkStorageType));
    }

    @WrapMethod(method = "loadWorld(Ljava/lang/String;)Ljava/util/concurrent/CompletableFuture;")
    private CompletableFuture<World> refixes$loadAfterPreviousGeneration(
            String name, Operation<CompletableFuture<World>> original) {
        return RetiredWorlds.afterRelease(
                name, ((Universe) (Object) this).validateWorldPath(name), () -> original.call(name));
    }

    @WrapMethod(
            method =
                    "makeWorld(Ljava/lang/String;Ljava/nio/file/Path;Lcom/hypixel/hytale/server/core/universe/world/WorldConfig;Z)Ljava/util/concurrent/CompletableFuture;")
    private CompletableFuture<World> refixes$makeAfterPreviousGeneration(
            String name,
            Path savePath,
            WorldConfig config,
            boolean start,
            Operation<CompletableFuture<World>> original) {
        return RetiredWorlds.afterRelease(name, savePath, () -> original.call(name, savePath, config, start));
    }

    @WrapMethod(
            method =
                    "lambda$removeWorld$0(Ljava/lang/String;Lcom/hypixel/hytale/server/core/universe/world/World;Ljava/util/UUID;Ljava/util/concurrent/CompletableFuture;Ljava/lang/Void;Ljava/lang/Throwable;)V")
    private void refixes$holdPathUntilDeleted(
            String name,
            World world,
            UUID uuid,
            CompletableFuture<Boolean> removal,
            Void ignored,
            Throwable error,
            Operation<Void> original) {
        CompletableFuture<Void> held = new CompletableFuture<>();
        RetiredWorlds.retainOwned(world, null, held);
        try {
            original.call(name, world, uuid, removal, ignored, error);
        } finally {
            held.complete(null);
        }
    }
}
