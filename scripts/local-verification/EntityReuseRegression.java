package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.util.EntityUpdateReuse;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.EmptyResourceStorage;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.ComponentUpdate;
import com.hypixel.hytale.protocol.ComponentUpdateType;
import com.hypixel.hytale.protocol.EntityUpdate;
import com.hypixel.hytale.protocol.ModelTransform;
import com.hypixel.hytale.protocol.NameplateUpdate;
import com.hypixel.hytale.protocol.Position;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.TransformUpdate;
import com.hypixel.hytale.protocol.packets.entities.EntityUpdates;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems.EntityViewer;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.receiver.IPacketReceiver;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.lang.foreign.MemorySegment;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

final class EntityReuseRegression {
    private static final int COUNT = 4096 + 17;

    private EntityReuseRegression() {}

    static void run() throws Exception {
        boolean pooling = EarlyOptions.isMixinEnabled("MixinEntityViewerReuse");
        require(!pooling || EntityUpdateReuse.ACTIVE, "EntityUpdateReuse is on but stayed inactive on a supported server");
        var world = SectionBackoffRegression.fixtureStore().getExternalData().getWorld();
        Store<EntityStore> store = EntityStore.REGISTRY.addStore(new EntityStore(world), EmptyResourceStorage.get());
        try {
            exercise(store, pooling);
            try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
                var fixture = new HandoffFixture(store, workers);
                fixture.delivery(pooling);
                if (pooling) {
                    fixture.departures();
                    fixture.copy();
                    fixture.concurrentDelivery();
                    fixture.foreignOwner();
                    fixture.boundAndRecovery();
                    fixture.transfer();
                }
            }
        } finally {
            EntityStore.REGISTRY.removeStore(store);
        }
        System.out.println("[LocalVerify] Entity delivery, copy, churn, removals and worker handoff PASS (pooling="
                + pooling + ")");
    }

    private static void exercise(Store<EntityStore> store, boolean pooling) throws Exception {
        var sender = new EntityTrackerSystems.SendPackets(EntityViewer.getComponentType());
        var refs = new ArrayList<Ref<EntityStore>>(COUNT);
        var original = new EntityViewer(128, new Inbox());
        for (int i = 0; i < COUNT; i++) {
            var ref = spawn(store, i);
            refs.add(ref);
            original.visible.add(ref);
            original.queueUpdate(ref, name(i));
        }
        var copy = new EntityViewer(original);
        copy.packetReceiver = new Inbox();
        var viewers = List.of(original, copy);
        var firstQueues = new ArrayList<Set<EntityTrackerSystems.EntityUpdate>>();
        for (int v = 0; v < viewers.size(); v++) {
            var viewer = viewers.get(v);
            if (!pooling) require(viewer.updates instanceof ConcurrentMap, "fallback replaced the native concurrent map");
            attach(store, viewer);
            for (int i = 0; i < COUNT; i++) viewer.queueUpdate(refs.get(i), position(i, v, 1));
            Set<EntityTrackerSystems.EntityUpdate> queues = Collections.newSetFromMap(new IdentityHashMap<>());
            queues.addAll(viewer.updates.values());
            firstQueues.add(queues);
        }
        send(store, sender);

        for (int v = 0; v < viewers.size(); v++) {
            var viewer = viewers.get(v);
            leave(viewer, refs.get(v));
            for (int i = 0; i < COUNT; i++) {
                if (i == v) continue;
                var ref = refs.get(i);
                viewer.queueRemove(ref, ComponentUpdateType.Nameplate);
                viewer.queueRemove(ref, ComponentUpdateType.Nameplate);
                if (i % 2 == 0) viewer.queueUpdate(ref, position(i, v, 2));
            }
            long reused = viewer.updates.values().stream().filter(firstQueues.get(v)::contains).count();
            require(reused == (pooling ? EntityUpdateReuse.POOL_LIMIT : 0), "unexpected reused queue count: " + reused);
        }
        send(store, sender);

        for (var viewer : viewers) {
            leave(viewer, refs.get(3));
            leave(viewer, refs.get(2));
        }
        store.removeEntity(refs.get(2), RemoveReason.REMOVE);
        send(store, sender);

        var replacement = spawn(store, COUNT);
        for (int v = 0; v < viewers.size(); v++) {
            var viewer = viewers.get(v);
            viewer.visible.add(refs.get(v));
            viewer.visible.add(refs.get(3));
            viewer.visible.add(replacement);
            viewer.queueUpdate(refs.get(v), position(v, v, 4));
            viewer.queueUpdate(refs.get(3), position(3, v, 4));
            viewer.queueUpdate(replacement, name(COUNT));
        }
        send(store, sender);
        send(store, sender);

        for (int v = 0; v < viewers.size(); v++) ((Inbox) viewers.get(v).packetReceiver).verify(v);
    }

    private static Ref<EntityStore> attach(Store<EntityStore> store, EntityViewer viewer) {
        var holder = EntityStore.REGISTRY.newHolder();
        holder.putComponent(EntityViewer.getComponentType(), viewer);
        return store.addEntity(holder, AddReason.SPAWN);
    }

    private static final class HandoffFixture {
        private final Store<EntityStore> store;
        private final ExecutorService workers;
        private final EntityTrackerSystems.SendPackets sender =
                new EntityTrackerSystems.SendPackets(EntityViewer.getComponentType());
        private final Inbox inbox = new Inbox();
        private final EntityViewer viewer = new EntityViewer(128, inbox);
        private final int first = COUNT + 1;
        private Ref<EntityStore> viewerRef;
        private final Ref<EntityStore> a, b, c, hidden;

        HandoffFixture(Store<EntityStore> store, ExecutorService workers) {
            this.store = store;
            this.workers = workers;
            viewerRef = attach(store, viewer);
            a = spawn(store, first);
            b = spawn(store, first + 1);
            c = spawn(store, first + 2);
            hidden = spawn(store, first + 3);
            viewer.visible.addAll(List.of(a, b, c));
        }

        void delivery(boolean pooling) throws Exception {
            viewer.queueUpdate(a, name(1));
            var pooled = viewer.updates.get(a);
            send(store, sender);
            inbox.receive(1);
            workers.submit(() -> {
                viewer.queueUpdate(a, name(2));
                viewer.queueRemove(b, ComponentUpdateType.Model);
            }).get();
            if (pooling) {
                require(viewer.updates.isEmpty(), "worker entered the viewer map before send");
                require(pooled.toUpdatesArray() == null && pooled.toRemovedArray() == null,
                        "worker wrote into an idle pooled update");
            } else {
                require(viewer.updates instanceof ConcurrentMap && viewer.updates.size() == 2,
                        "disabled reuse deferred native worker calls");
            }
            viewer.queueUpdate(c, name(3));
            require((viewer.updates.get(c) == pooled) == pooling, "worker took an idle update from the pool");
            workers.submit(() -> {
                viewer.queueUpdate(c, name(4));
                viewer.queueRemove(c, ComponentUpdateType.Item);
            }).get();
            if (pooling) {
                require(Arrays.equals(pooled.toUpdatesArray(), new ComponentUpdate[]{name(3)})
                                && pooled.toRemovedArray() == null,
                        "worker wrote into a live pooled update");
            }
            send(store, sender);
            var packet = inbox.receive(3);
            expect(packet, first, null, name(2));
            expect(packet, first + 1, ComponentUpdateType.Model);
            expect(packet, first + 2, ComponentUpdateType.Item, name(3), name(4));

            expectInvisible(() -> viewer.queueUpdate(hidden, name(5)));
            expectInvisible(() -> viewer.queueRemove(hidden, ComponentUpdateType.Item));
            if (!pooling) {
                workers.submit(() -> {
                    expectInvisible(() -> viewer.queueUpdate(hidden, name(5)));
                    expectInvisible(() -> viewer.queueRemove(hidden, ComponentUpdateType.Item));
                }).get();
                send(store, sender);
                require(inbox.pending.isEmpty(), "disabled reuse replayed a worker call");
            }
        }

        void departures() throws Exception {

            viewer.visible.add(hidden);
            var invalid = spawn(store, first + 4);
            viewer.visible.add(invalid);
            workers.submit(() -> {
                viewer.queueUpdate(hidden, name(6));
                viewer.queueRemove(hidden, ComponentUpdateType.Model);
                viewer.queueUpdate(invalid, name(7));
                viewer.queueRemove(a, ComponentUpdateType.Item);
            }).get();
            leave(viewer, hidden);
            leave(viewer, a);
            store.removeEntity(invalid, RemoveReason.REMOVE);
            workers.submit(() -> viewer.queueUpdate(hidden, name(8))).get();
            send(store, sender);
            inbox.receive(0, id(first));
            viewer.visible.add(hidden);
            send(store, sender);
            require(inbox.pending.isEmpty(), "discarded updates came back when visibility returned");
        }

        void copy() throws Exception {

            workers.submit(() -> {
                viewer.queueRemove(b, ComponentUpdateType.Model);
                viewer.queueUpdate(b, name(9));
            }).get();
            require(viewer.updates.isEmpty(), "worker modified the original before copy");
            var copy = new EntityViewer(viewer);
            copy.packetReceiver = new Inbox();
            var copyRef = attach(store, copy);
            var originalUpdate = viewer.updates.get(b);
            require(originalUpdate != null && originalUpdate != copy.updates.get(b), "copy shared a parked update");
            viewer.queueUpdate(b, name(10));
            send(store, sender);
            expect(inbox.receive(1), first + 1, ComponentUpdateType.Model, name(9), name(10));
            expect(((Inbox) copy.packetReceiver).receive(1), first + 1, ComponentUpdateType.Model, name(9));
            store.removeEntity(copyRef, RemoveReason.REMOVE);
            viewer.queueUpdate(b, name(11));
            require(viewer.updates.get(b) == originalUpdate, "drained update did not return to the pool");
            send(store, sender);
            expect(inbox.receive(1), first + 1, null, name(11));
        }

        void concurrentDelivery() throws Exception {

            int producers = 8;
            int perProducer = 64;
            var barrier = new CyclicBarrier(producers + 1);
            var tasks = new ArrayList<Future<?>>();
            for (int i = 1; i <= producers; i++) {
                int worker = i;
                tasks.add(workers.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    for (int j = 0; j < perProducer; j++) viewer.queueUpdate(c, name(worker * perProducer + j));
                    viewer.queueRemove(c, ComponentUpdateType.values()[worker]);
                    return null;
                }));
            }
            barrier.await(10, TimeUnit.SECONDS);
            for (int i = 0; i < perProducer; i++) viewer.queueUpdate(c, name(i));
            for (var task : tasks) task.get();
            var live = viewer.updates.get(c);
            require(live.toUpdatesArray().length == perProducer && live.toRemovedArray() == null,
                    "producers mutated world-thread state before send");
            send(store, sender);
            var combined = inbox.receive(1).get(id(first + 2));
            require(Arrays.equals(combined.removed, Arrays.copyOfRange(ComponentUpdateType.values(), 1, producers + 1)),
                    "missing or duplicate worker removal");
            var expected = new HashSet<ComponentUpdate>();
            for (int i = 0; i < (producers + 1) * perProducer; i++) expected.add(name(i));
            for (var update : combined.updates) require(expected.remove(update), "duplicate or corrupt worker payload");
            require(expected.isEmpty(), "lost worker updates: " + expected.size());
            send(store, sender);
            require(inbox.pending.isEmpty(), "parked batch replayed in the next tick");
        }

        void foreignOwner() throws Exception {
            var added = new EntityViewer(128, new Inbox());
            var replaced = new EntityViewer(128, new Inbox());
            var loose = new EntityViewer(128, new Inbox());
            store.putComponent(a, EntityViewer.getComponentType(), added);
            store.replaceComponent(viewerRef, EntityViewer.getComponentType(), replaced);
            loose.visible.add(a);
            loose.queueUpdate(a, name(12));

            workers.submit(() -> {
                var world = SectionBackoffRegression.fixtureStore().getExternalData().getWorld();
                var foreign = EntityStore.REGISTRY.addStore(new EntityStore(world), EmptyResourceStorage.get());
                try {
                    var target = spawn(foreign, first + 5);
                    added.queueUpdate(target, name(12));
                    replaced.queueRemove(target, ComponentUpdateType.Model);
                    loose.queueUpdate(target, name(12));
                    loose.queueRemove(a, ComponentUpdateType.Model);
                } finally {
                    EntityStore.REGISTRY.removeStore(foreign);
                }
                return null;
            }).get();
            var claimed = loose.updates.get(a);
            require(loose.updates.size() == 1 && claimed.toRemovedArray() == null
                            && Arrays.equals(claimed.toUpdatesArray(), new ComponentUpdate[]{name(12)}),
                    "a second thread wrote into a viewer outside any store");
            send(store, sender);
            require(((Inbox) added.packetReceiver).pending.isEmpty() && ((Inbox) replaced.packetReceiver).pending.isEmpty(),
                    "a foreign store's owner thread bypassed handoff");
            store.replaceComponent(viewerRef, EntityViewer.getComponentType(), viewer);
        }

        void boundAndRecovery() throws Exception {
            store.removeEntity(viewerRef, RemoveReason.REMOVE);
            workers.submit(() -> {
                for (int i = 0; i < EntityUpdateReuse.PENDING_LIMIT; i++) viewer.queueRemove(b, ComponentUpdateType.Item);
                viewer.queueUpdate(c, name(13));
            }).get();
            viewer.queueUpdate(c, name(13));
            require(viewer.updates.isEmpty(), "detached calls entered the viewer map");
            viewerRef = attach(store, viewer);
            send(store, sender);
            expect(inbox.receive(1), first + 1, ComponentUpdateType.Item);
            workers.submit(() -> viewer.queueUpdate(c, name(14))).get();
            send(store, sender);
            expect(inbox.receive(1), first + 2, null, name(14));
        }

        void transfer() throws Exception {
            var holder = store.removeEntity(viewerRef, RemoveReason.REMOVE);
            workers.submit(() -> viewer.queueUpdate(b, name(15))).get();
            require(EntityTrackerSystems.clear(holder), "transfer holder lost its viewer");
            viewerRef = store.addEntity(holder, AddReason.SPAWN);
            viewer.visible.add(b);
            send(store, sender);
            require(inbox.pending.isEmpty(), "a call parked before a world transfer was delivered after it");
            workers.submit(() -> viewer.queueRemove(b, ComponentUpdateType.Model)).get();
            send(store, sender);
            expect(inbox.receive(1), first + 1, ComponentUpdateType.Model);
        }
    }

    private static void expectInvisible(Runnable call) {
        try {
            call.run();
            throw new AssertionError("invisible entity accepted by synchronous queue");
        } catch (IllegalArgumentException ex) {
            require("Entity is not visible!".equals(ex.getMessage()), "wrong visibility error");
        }
    }

    private static void expect(Map<Integer, EntityUpdate> packet, int entity, ComponentUpdateType removal,
            ComponentUpdate... payload) {
        var expected = new EntityUpdate(id(entity), removal == null ? null : new ComponentUpdateType[]{removal},
                payload.length == 0 ? null : payload);
        require(expected.equals(packet.get(id(entity))), "incorrect handoff payload for entity " + entity);
    }

    private static int id(int i) {
        return 7001 + i * 3;
    }

    private static NameplateUpdate name(int i) {
        return new NameplateUpdate("entity-" + i, null);
    }

    private static TransformUpdate position(int i, int viewer, int tick) {
        return new TransformUpdate(new ModelTransform(new Position(i + 0.25, 30 + tick, -i - viewer - 0.5), null, null));
    }

    private static Ref<EntityStore> spawn(Store<EntityStore> store, int i) {
        var holder = EntityStore.REGISTRY.newHolder();
        holder.putComponent(NetworkId.getComponentType(), new NetworkId(id(i)));
        return store.addEntity(holder, AddReason.SPAWN);
    }

    @SuppressWarnings("unchecked")
    private static void leave(EntityViewer viewer, Ref<EntityStore> ref) throws Exception {
        require(viewer.visible.remove(ref), "entity missing from visible set before departure");
        var left = (List<Ref<EntityStore>>) SectionBackoffRegression.fieldValue(EntityViewer.class, viewer, "left");
        left.add(ref);
    }

    private static void send(Store<EntityStore> store, EntityTrackerSystems.SendPackets sender) {
        store.forEachChunk(EntityViewer.getComponentType(), (chunk, buffer) -> {
            for (int i = 0; i < chunk.size(); i++) sender.tick(0.05f, i, chunk, store, buffer);
        });
    }

    private static final class Inbox implements IPacketReceiver {
        private final ArrayDeque<EntityUpdates> pending = new ArrayDeque<>();

        @Override
        public void write(ToClientPacket packet) {
            throw new AssertionError("Expected uncached entity delivery");
        }

        @Override
        public void writeNoCache(ToClientPacket packet) {
            pending.addLast((EntityUpdates) packet);
        }

        void verify(int viewer) {
            require(pending.size() == 4, "unexpected delivery count for viewer " + viewer + ": " + pending.size());
            var first = receive(COUNT);
            var changed = receive(COUNT - 1, id(viewer));
            for (int i = 0; i < COUNT; i++) {
                var initial = first.get(id(i));
                require(new EntityUpdate(id(i), null, new ComponentUpdate[]{name(i), position(i, viewer, 1)}).equals(initial),
                        "wrong initial name or transform for entity " + i + ", viewer " + viewer);
                if (i == viewer) continue;
                var removed = ComponentUpdateType.fromValue(initial.updates[0].getTypeId());
                var updates = i % 2 == 0 ? new ComponentUpdate[]{position(i, viewer, 2)} : null;
                require(new EntityUpdate(id(i), new ComponentUpdateType[]{removed}, updates).equals(changed.get(id(i))),
                        "wrong component removal or movement for entity " + i + ", viewer " + viewer);
            }
            receive(0, id(2), id(3));
            var joined = receive(3);
            for (int i : new int[]{viewer, 3}) {
                require(new EntityUpdate(id(i), null, new ComponentUpdate[]{position(i, viewer, 4)}).equals(joined.get(id(i))),
                        "wrong transform after re-entry for entity " + i + ", viewer " + viewer);
            }
            require(new EntityUpdate(id(COUNT), null, new ComponentUpdate[]{name(COUNT)}).equals(joined.get(id(COUNT))),
                    "replacement entity inherited a stale component or removal");
        }

        private Map<Integer, EntityUpdate> receive(int count, int... removed) {
            var packet = pending.removeFirst();
            var bytes = MemorySegment.ofArray(new byte[packet.computeSize()]);
            require(packet.serialize(bytes, 0) == bytes.byteSize(), "entity packet size changed during delivery");
            var decoded = EntityUpdates.toObject(bytes);
            if (decoded.removed != null) Arrays.sort(decoded.removed);
            require(Arrays.equals(decoded.removed, removed.length == 0 ? null : removed), "wrong entity removals");
            require(decoded.updates != null && decoded.updates.length == count, "wrong entity update count");
            var byId = new HashMap<Integer, EntityUpdate>();
            for (var entry : decoded.updates) {
                require(byId.put(entry.networkId, entry) == null, "duplicate update for network ID " + entry.networkId);
            }
            return byId;
        }
    }
}
