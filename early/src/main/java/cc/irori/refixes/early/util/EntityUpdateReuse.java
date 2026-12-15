package cc.irori.refixes.early.util;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.ComponentUpdate;
import com.hypixel.hytale.protocol.ComponentUpdateType;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems.EntityViewer;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;

public final class EntityUpdateReuse {
    private static final HytaleLogger LOGGER = Logs.logger();

    public static final boolean ACTIVE = queueingIsSingleThreaded();

    public static final int POOL_LIMIT = 4096;
    public static final int PENDING_LIMIT = 65_536;

    private EntityUpdateReuse() {}

    public static final class Handoff {
        private volatile Store<EntityStore> owner;
        private boolean claimable = true;
        private volatile ArrayDeque<Pending> pending;

        public synchronized void bind(Store<EntityStore> store) {
            claimable = false;
            owner = store;
        }

        public boolean onThread(Ref<EntityStore> ref) {
            var store = owner;
            if (store == null) store = claim(ref);
            return store != null && store.isInThread();
        }

        private synchronized Store<EntityStore> claim(Ref<EntityStore> ref) {
            if (claimable && ref != null && ref.getStore().isInThread()) {
                claimable = false;
                owner = ref.getStore();
            }
            return owner;
        }

        public void park(Ref<EntityStore> ref, ComponentUpdate update, ComponentUpdateType removal) {
            if (ref == null) throw new IllegalArgumentException("Entity is not visible!");
            synchronized (this) {
                var queue = pending;
                if (queue == null) pending = queue = new ArrayDeque<>();
                if (queue.size() < PENDING_LIMIT) {
                    queue.addLast(new Pending(ref, update, removal));
                    return;
                }
            }
            LOGGER.atWarning().atMostEvery(1, TimeUnit.MINUTES).log(
                    "Dropped an entity update that another thread queued for a player whose world is not sending"
                            + " entity updates: %d are already waiting (EntityUpdateReuse)",
                    PENDING_LIMIT);
        }

        public synchronized void clear() {
            pending = null;
        }

        public void drain(EntityViewer viewer) {
            if (pending == null) return;
            var store = owner;
            if (store == null || !store.isInThread()) return;
            ArrayDeque<Pending> batch;
            synchronized (this) {
                batch = pending;
                pending = null;
            }
            if (batch == null) return;
            for (var call : batch) {
                var ref = call.ref;
                if (ref.getStore() != store || !ref.isValid() || !viewer.visible.contains(ref)) continue;
                if (call.update != null) viewer.queueUpdate(ref, call.update);
                else viewer.queueRemove(ref, call.removal);
            }
        }

        private record Pending(Ref<EntityStore> ref, ComponentUpdate update, ComponentUpdateType removal) {}
    }

    private static boolean queueingIsSingleThreaded() {
        try {
            Method method = EntityTickingSystem.class.getDeclaredMethod("maybeUseParallel", int.class, int.class);
            method.setAccessible(true);
            if (!(boolean) method.invoke(null, Integer.MAX_VALUE, Integer.MAX_VALUE)) return true;
            LOGGER.atWarning().log(
                    "Entity tracker updates can be queued in parallel, EntityUpdateReuse stays inactive");
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.atWarning().withCause(e).log(
                    "Could not check parallel entity tracking, EntityUpdateReuse stays inactive");
        }
        return false;
    }
}
