package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.accessor.EntityFilterFlockAccess;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.flock.FlockMembership;
import com.hypixel.hytale.server.flock.corecomponents.EntityFilterFlock;
import com.hypixel.hytale.server.npc.movement.FlockMembershipType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(EntityFilterFlock.class)
public abstract class MixinEntityFilterFlockAccess implements EntityFilterFlockAccess {
    @Shadow
    @Final
    protected FlockMembershipType flockMembership;

    @Shadow
    @Final
    protected static ComponentType<EntityStore, FlockMembership> FLOCK_MEMBERSHIP_COMPONENT_TYPE;

    @Override
    public ComponentType<EntityStore, FlockMembership> refixes$notMemberType() {
        return flockMembership == FlockMembershipType.NotMember ? FLOCK_MEMBERSHIP_COMPONENT_TYPE : null;
    }
}
