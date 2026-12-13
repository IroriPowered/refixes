package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.RandomTickScope;
import com.hypixel.hytale.builtin.randomtick.RandomTickSystem;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RandomTickSystem.class)
public class MixinRandomTickSaveScope {

    @WrapMethod(
            method =
                    "tick(FILcom/hypixel/hytale/component/ArchetypeChunk;Lcom/hypixel/hytale/component/Store;Lcom/hypixel/hytale/component/CommandBuffer;)V",
            require = 1,
            allow = 1)
    private void refixes$coalesceRandomTickSaves(
            float dt,
            int index,
            ArchetypeChunk<ChunkStore> archetypeChunk,
            Store<ChunkStore> store,
            CommandBuffer<ChunkStore> commandBuffer,
            Operation<Void> original) {
        int[] depth = RandomTickScope.enter();
        try {
            original.call(dt, index, archetypeChunk, store, commandBuffer);
        } finally {
            RandomTickScope.exit(depth);
        }
    }
}
