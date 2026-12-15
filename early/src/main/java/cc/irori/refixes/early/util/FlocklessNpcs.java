package cc.irori.refixes.early.util;

import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.flock.FlockMembership;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import java.util.Map;
import java.util.WeakHashMap;

public final class FlocklessNpcs {
    private static final Map<Store<EntityStore>, long[]> COUNTS = new WeakHashMap<>();
    private static Query<EntityStore> query;

    private FlocklessNpcs() {}

    public static void invalidate(Store<EntityStore> store) {
        synchronized (COUNTS) {
            long[] entry = COUNTS.get(store);
            if (entry != null) entry[0] = Long.MIN_VALUE;
        }
    }

    public static boolean none(Store<EntityStore> store) {
        World world = store.getExternalData().getWorld();
        long tick = world.getTick();
        long[] entry;
        synchronized (COUNTS) {
            entry = COUNTS.computeIfAbsent(store, s -> new long[] {Long.MIN_VALUE, 0});
        }
        if (entry[0] != tick) {
            if (query == null) {
                query = Query.and(NPCComponent.getComponentType(), Query.not(FlockMembership.getComponentType()));
            }
            entry[1] = store.getEntityCountFor(query);
            entry[0] = tick;
        }
        return entry[1] == 0;
    }
}
