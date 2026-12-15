package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.accessor.EntityFilterFlockAccess;
import com.hypixel.hytale.server.flock.corecomponents.EntityFilterFlock;
import com.hypixel.hytale.server.npc.movement.FlockMembershipType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityFilterFlock.class)
public interface MixinEntityFilterFlockAccess extends EntityFilterFlockAccess {

    @Override
    @Accessor("flockMembership")
    FlockMembershipType refixes$flockMembership();
}
