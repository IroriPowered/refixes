package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.FlockSearch;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.role.support.EntityList;
import com.hypixel.hytale.server.npc.role.support.PositionCache;
import java.util.function.BiPredicate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(EntityList.class)
public abstract class MixinFlockSearch implements FlockSearch {
    @Shadow
    @Final
    protected BiPredicate<Ref<EntityStore>, ComponentAccessor<EntityStore>> validator;

    @Override
    public boolean refixes$nativeNpcValidator() {
        return validator == PositionCache.IS_VALID_NPC;
    }
}
