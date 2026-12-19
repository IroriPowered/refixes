package cc.irori.refixes.early.accessor;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.flock.FlockMembership;

public interface EntityFilterFlockAccess {

    ComponentType<EntityStore, FlockMembership> refixes$notMemberType();
}
