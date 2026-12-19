package local.hyinit.verify;

import static local.hyinit.verify.SectionBackoffRegression.allocate;
import static local.hyinit.verify.SectionBackoffRegression.setDeclared;

import cc.irori.refixes.early.EarlyOptions;
import cc.irori.refixes.early.util.PatchCounters;
import com.hypixel.hytale.common.collection.BucketItemPool;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistry;
import com.hypixel.hytale.component.EmptyResourceStorage;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.IResourceStorage;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Resource;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.asset.type.attitude.Attitude;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.flock.FlockMembership;
import com.hypixel.hytale.server.flock.FlockMembershipSystems;
import com.hypixel.hytale.server.flock.corecomponents.EntityFilterFlock;
import com.hypixel.hytale.server.flock.corecomponents.builders.BuilderEntityFilterFlock;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.ComponentContext;
import com.hypixel.hytale.server.npc.asset.builder.SlotMapper;
import com.hypixel.hytale.server.npc.blackboard.view.attitude.AttitudeView;
import com.hypixel.hytale.server.npc.blackboard.view.attitude.IAttitudeProvider;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.components.SortBufferProviderResource;
import com.hypixel.hytale.server.npc.corecomponents.IEntityFilter;
import com.hypixel.hytale.server.npc.corecomponents.ISensorEntityPrioritiser;
import com.hypixel.hytale.server.npc.corecomponents.entity.SensorEntity;
import com.hypixel.hytale.server.npc.corecomponents.entity.builders.BuilderSensorEntity;
import com.hypixel.hytale.server.npc.corecomponents.entity.filters.EntityFilterAttitude;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.movement.FlockMembershipType;
import com.hypixel.hytale.server.npc.movement.FlockPlayerMembership;
import com.hypixel.hytale.server.npc.movement.controllers.MotionControllerBase;
import com.hypixel.hytale.server.npc.movement.controllers.MotionControllerWalk;
import com.hypixel.hytale.server.npc.role.RoleDebugFlags;
import com.hypixel.hytale.server.npc.role.support.DebugSupport;
import com.hypixel.hytale.server.npc.role.support.EntityList;
import com.hypixel.hytale.server.npc.role.support.MotionContextSupport;
import com.hypixel.hytale.server.npc.role.support.PositionCache;
import com.hypixel.hytale.server.npc.role.support.WorldSupport;
import com.hypixel.hytale.server.npc.sensorinfo.EntityPositionProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.EnumSet;
import java.util.Random;
import org.joml.Vector3d;

final class FlockGateRegression {
    private static final boolean ENABLED = EarlyOptions.isMixinEnabled("MixinFlockSensorGate");

    static void run() throws Exception {
        var store = detachedStore();
        var debug = new DebugSupport();
        var cache = new PositionCache();
        var attitudes = attitudes(store);
        var self = npc(0, FlockMembership.Type.LEADER);
        self.putComponent(DebugSupport.getComponentType(), debug);
        self.putComponent(PositionCache.getComponentType(), cache);
        self.putComponent(WorldSupport.getComponentType(), attitudes);
        var motion = new MotionContextSupport();
        var walk = allocate(MotionControllerWalk.class);
        setDeclared(MotionControllerBase.class, walk, "componentSelector", new Vector3d(1, 0, 1));
        motion.setActiveMotionController(walk);
        self.putComponent(MotionContextSupport.getComponentType(), motion);

        var source = new Ref<>(store, 0);
        var near = new Ref<>(store, 1);
        var middle = new Ref<>(store, 2);
        var far = new Ref<>(store, 3);
        var outside = new Ref<>(store, 4);
        var pending = npc(7, FlockMembership.Type.JOINING);
        var chunks = new ArchetypeChunk<?>[] {
            attach(source, self), attach(near, npc(2, FlockMembership.Type.MEMBER)),
            attach(middle, npc(4, FlockMembership.Type.MEMBER)), attach(far, pending),
            attach(outside, npc(11, FlockMembership.Type.MEMBER))
        };
        setDeclared(Store.class, store, "archetypeChunks", chunks);
        setDeclared(Store.class, store, "archetypeSize", chunks.length);
        var support = new ExecutionSupport();
        support.populateFromEntity(source, store);
        EntityList npcs = cache.getNpcs();
        npcs.setBucketItemPool(new BucketItemPool<>());
        npcs.configureWithPreSortedArray(new int[] {5, 10, 15});
        npcs.add(middle, 16);
        npcs.add(near, 4);
        npcs.add(far, 49);
        npcs.add(outside, 121);

        var flock = new EntityFilterFlock(new NotMember());
        var mob = new Mob(flock).build(null);
        long before = skips();
        require(!finds(npcs, far), "Dirty first bucket should hide the farther candidate before scanning");
        require(!mob.matches(source, support, 0, store), "JOINING must count as present even without a flock ref");
        require(finds(npcs, far), "Failed Mob scan hid the farther candidate from the next range query");
        require(npcs.getBucket(0).getItems()[0].item == near && !npcs.getBucket(1).isUnsorted()
                        && npcs.getBucket(2).isUnsorted(),
                "Only intersecting buckets should be sorted, in native distance order");
        require(!mob.matches(source, support, 0, store), "Already-sorted all-flocked scan found a match");
        requireSkips(before, 2, "Dirty and already-sorted scans should both skip candidate filtering");

        debug.setDebugFlags(EnumSet.of(RoleDebugFlags.VisSensorRanges));
        require(!mob.matches(source, support, 0, store), "Visualization changed the target");
        var checks = debug.getEntityVisData();
        require(checks != null && checks.size() == 3 && checks.containsKey(near) && checks.containsKey(middle)
                        && checks.containsKey(far),
                "Visualization omitted an in-range rejection or included an out-of-range one");
        int color = debug.getSensorVisData().getFirst().colorIndex();
        for (var marks : checks.values()) {
            require(marks.size() == 1 && marks.getFirst().equals(new DebugSupport.EntityVisData(color, false)),
                    "Rejection marker did not belong to the visible sensor range");
        }
        debug.setDebugFlags(EnumSet.of(RoleDebugFlags.TraceSensorFailures));
        require(!mob.matches(source, support, 0, store), "Trace mode changed the target");
        debug.setDebugFlags(EnumSet.noneOf(RoleDebugFlags.class));
        var projected = new Mob(flock);
        projected.projected = true;
        require(!projected.build(null).matches(source, support, 0, store), "Projected search found a match");
        requireSkips(before, 2, "Visualized, debug and projected searches must stay native");

        attitudes.overrideAttitude(far, Attitude.FRIENDLY, 0.01);
        var friendly = new EntityFilterAttitude(new Attitude[] {Attitude.FRIENDLY});
        require(!new Mob(flock, friendly).build(null).matches(source, support, 0, store),
                "Flocked NPC passed NotMember after Attitude");
        attitudes.tick(0.02f);
        var second = new Mob(friendly).build(null);
        require(second.matches(source, support, 0, store) && target(second) == far,
                "Skipping a preceding Attitude filter changed the next sensor's target");
        attitudes.tick(0.1f);
        require(!second.matches(source, support, 0, store), "Friendly target remained after cache expiry");

        var custom = new EntityFilterFlock(new NotMember()) {
            @Override
            public boolean matchesEntity(Ref<EntityStore> ref, Ref<EntityStore> candidate,
                    ExecutionSupport execution, Store<EntityStore> entities) {
                return candidate == middle;
            }
        };
        var alternate = new Mob(custom).build(null);
        require(alternate.matches(source, support, 0, store) && target(alternate) == middle,
                "A customized flock filter was treated as native NotMember");
        require(!mob.matches(source, support, 0, store), "Disabling visualization changed target selection");
        requireSkips(before, 3, "Gate did not resume on the same role after clearing debug flags");

        var membership = pending.getComponent(FlockMembership.getComponentType());
        pending.removeComponent(FlockMembership.getComponentType());
        chunks[far.getIndex()] = attach(far, pending);
        new FlockMembershipSystems.RefChange(FlockMembership.getComponentType())
                .onComponentRemoved(far, membership, store, new CommandBuffer<EntityStore>(store) {});
        require(mob.matches(source, support, 0, store) && target(mob) == far,
                "Failed join did not make the same NPC selectable in this tick");
        requireSkips(before, 3, "Mixed-world search skipped an eligible candidate");

        var mouse = npc(11, FlockMembership.Type.MEMBER);
        mouse.removeComponent(FlockMembership.getComponentType());
        chunks[outside.getIndex()] = attach(outside, mouse);
        pending.putComponent(FlockMembership.getComponentType(), membership);
        chunks[far.getIndex()] = attach(far, pending);
        require(!mob.matches(source, support, 0, store), "Distant nonmember affected a local search");
        mouse.getComponent(TransformComponent.getComponentType()).getPosition().set(1, 0, 0);
        require(!mob.matches(source, support, 0, store), "Movement bypassed the cached distance");
        requireSkips(before, 5, "A distant nonmember disabled the gate");
        var firstItem = npcs.getBucket(0).getItems()[0];
        firstItem.set(outside, 1);
        require(mob.matches(source, support, 0, store) && target(mob) == outside,
                "An in-place bucket replacement hid an eligible NPC");
        firstItem.set(near, 4);

        var rng = new Random(17);
        var expected = new Random(17);
        var visits = new StringBuilder();
        var effect = new EntityFilterFlock(new NotMember()) {
            @Override public int cost() { return HIGH_COST; }

            @Override
            public boolean matchesEntity(Ref<EntityStore> ref, Ref<EntityStore> candidate,
                    ExecutionSupport execution, Store<EntityStore> entities) {
                visits.append(candidate.getIndex()).append(':').append(rng.nextInt()).append(',');
                return true;
            }
        };
        var ordered = new Mob(flock, effect).build(null);
        npcs.clear();
        npcs.add(near, 4);
        npcs.add(middle, 16);
        require(!ordered.matches(source, support, 0, store) && visits.isEmpty(), "Member rejection ran a later filter");
        npcs.add(outside, 1);
        require(ordered.matches(source, support, 0, store) && target(ordered) == outside,
                "Insertion into a sorted bucket hid the closest nonmember");
        mouse.getComponent(TransformComponent.getComponentType()).getPosition().set(100, 0, 0);
        require(ordered.matches(source, support, 0, store) && target(ordered) == outside,
                "Moving away hid a cached in-range nonmember");
        require(visits.toString().equals("4:" + expected.nextInt() + ",4:" + expected.nextInt() + ","),
                "Changed later filter visits or random draws: " + visits);
        requireSkips(before, 6, "Gate must fall back on a local nonmember");

        npcs.clear();
        npcs.add(middle, 16);
        npcs.add(near, 4);
        npcs.add(far, 49);
        require(!mob.matches(source, support, 0, store), "Replaced bucket retained the old nonmember");
        npcs.clear();
        npcs.add(middle, 16);
        npcs.add(outside, 4);
        npcs.add(far, 49);
        require(mob.matches(source, support, 0, store) && target(mob) == outside,
                "A same-size refill reused a stale membership proof");
        var narrow = new Mob(flock);
        narrow.min = 3;
        var narrowSensor = narrow.build(null);
        require(!narrowSensor.matches(source, support, 0, store), "Minimum range failed to exclude the mouse");
        var moved = npcs.getBucket(0).getItems()[0];
        moved.squaredDistance = 9;
        require(narrowSensor.matches(source, support, 0, store) && target(narrowSensor) == outside,
                "Changing only the cached distance to the inclusive minimum hid an eligible NPC");
        moved.squaredDistance = 4;
        require(mob.matches(source, support, 0, store) && target(mob) == outside,
                "A different sensor reused a narrower range proof");
        requireSkips(before, 8, "Narrow and wide ranges shared a result");

        var invalidate = Ref.class.getDeclaredMethod("invalidate");
        invalidate.setAccessible(true);
        invalidate.invoke(outside);
        require(!mob.matches(source, support, 0, store), "Despawned ref was still eligible");
        requireSkips(before, 8, "Invalid references must stay native");
        var index = Ref.class.getDeclaredMethod("setIndex", int.class);
        index.setAccessible(true);
        index.invoke(outside, 4);
        chunks[4] = attach(outside, npc(2, FlockMembership.Type.JOINING));
        require(!mob.matches(source, support, 0, store), "Rebound JOINING entity was selectable");
        chunks[4] = attach(outside, mouse);
        require(mob.matches(source, support, 0, store) && target(mob) == outside,
                "Loading an NPC without a role model or bounding box left a stale proof");
        requireSkips(before, 9, "Rebound refs did not invalidate membership");

        var passive = npc(1, FlockMembership.Type.MEMBER);
        passive.removeComponent(NPCComponent.getComponentType());
        passive.removeComponent(FlockMembership.getComponentType());
        chunks[4] = attach(outside, passive);
        require(!mob.matches(source, support, 0, store), "An incomplete entity passed the NPC validator");
        chunks[4] = attach(outside, mouse);
        require(mob.matches(source, support, 0, store) && target(mob) == outside,
                "Completing the NPC during loading failed to make it selectable");
        requireSkips(before, 9, "Missing membership must fall back to the native validator");

        npcs.clear();
        npcs.add(near, 4);
        npcs.add(far, 49);
        npcs.add(middle, 121);
        npcs.getBucket(0).getItems()[0].squaredDistance = 100;
        require(!mob.matches(source, support, 0, store), "The upper range is exclusive");
        boolean found = npcs.testAnyEntityDistanceSquared(225,
                (wanted, candidate, unused, entities, d) -> candidate == wanted, middle, null, 0, store);
        require(!found && npcs.getBucket(1).isUnsorted() && npcs.getBucket(2).isUnsorted(),
                "Scanning past the upper cutoff changed the next range query");
        requireSkips(before, 10, "Upper cutoff must preserve the native scan boundary");

        int[] validations = {0};
        var customList = new EntityList(new BucketItemPool<>(), (candidate, accessor) -> {
            validations[0]++;
            return true;
        });
        customList.configureWithPreSortedArray(new int[] {10});
        customList.add(near, 4);
        setDeclared(PositionCache.class, cache, "npcs", customList);
        require(!mob.matches(source, support, 0, store) && validations[0] == 1,
                "A custom validator lost its side effect");
        requireSkips(before, 10, "Custom list validators must stay native");
    }

    private static boolean finds(EntityList npcs, Ref<EntityStore> wanted) {
        return npcs.testAnyEntityDistanceSquared(100, (expected, candidate, unused, store, d) -> candidate == expected,
                wanted, null, 0, wanted.getStore());
    }

    private static Ref<EntityStore> target(SensorEntity sensor) {
        return ((EntityPositionProvider) sensor.getSensorInfo()).getTarget();
    }

    private static long skips() {
        return PatchCounters.snapshot().stream().filter(c -> c.key().equals("FlockSensorGate"))
                .findFirst().orElseThrow().effect();
    }

    private static void requireSkips(long before, int expected, String message) {
        require(!ENABLED || PatchCounters.ENABLED, "Diagnostics.PatchCounters must be on to prove that the gate fires");
        require(skips() - before == (ENABLED ? expected : 0), message);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    @SuppressWarnings("unchecked")
    private static Store<EntityStore> detachedStore() throws Exception {
        var ctor = Store.class.getDeclaredConstructor(ComponentRegistry.class, int.class, Object.class, IResourceStorage.class);
        ctor.setAccessible(true);
        var external = new EntityStore(SectionBackoffRegression.setupPhaseWorld());
        var store = (Store<EntityStore>) ctor.newInstance(EntityStore.REGISTRY, 0, external, EmptyResourceStorage.get());
        int index = SortBufferProviderResource.getResourceType().getIndex();
        var resources = new Resource<?>[index + 1];
        resources[index] = new SortBufferProviderResource();
        setDeclared(Store.class, store, "resources", resources);
        return store;
    }

    private static WorldSupport attitudes(Store<EntityStore> store) throws Exception {
        var support = allocate(WorldSupport.class);
        var view = new AttitudeView(store.getExternalData().getWorld());
        view.registerProvider(IAttitudeProvider.OVERRIDE_PRIORITY + 1, (r, role, t, s) -> Attitude.NEUTRAL);
        setDeclared(WorldSupport.class, support, "attitudeView", view);
        setDeclared(WorldSupport.class, support, "attitudeOverrideMemory", new Int2ObjectOpenHashMap<>());
        support.requireAttitudeCache();
        support.tick(0);
        return support;
    }

    private static Holder<EntityStore> npc(int x, FlockMembership.Type type) {
        var holder = EntityStore.REGISTRY.newHolder();
        var transform = new TransformComponent();
        transform.getPosition().set(x, 0, 0);
        holder.putComponent(TransformComponent.getComponentType(), transform);
        holder.putComponent(NPCComponent.getComponentType(), new NPCComponent());
        var membership = new FlockMembership();
        membership.setMembershipType(type);
        holder.putComponent(FlockMembership.getComponentType(), membership);
        return holder;
    }

    private static ArchetypeChunk<EntityStore> attach(Ref<EntityStore> ref, Holder<EntityStore> holder) throws Exception {
        var chunk = new ArchetypeChunk<>(ref.getStore(), holder.getArchetype());
        var position = Ref.class.getDeclaredMethod("setPosition", ArchetypeChunk.class, int.class);
        position.setAccessible(true);
        position.invoke(ref, chunk, chunk.addEntity(ref, holder));
        return chunk;
    }

    private static final class NotMember extends BuilderEntityFilterFlock {
        NotMember() {
            flockMembership = FlockMembershipType.NotMember;
            flockPlayerMembership = FlockPlayerMembership.Any;
        }
    }

    private static final class Mob extends BuilderSensorEntity {
        private final IEntityFilter[] predicates;
        private boolean projected;
        private double min;

        Mob(IEntityFilter... predicates) { this.predicates = predicates; }

        @Override public IEntityFilter[] getFilters(BuilderSupport s, ISensorEntityPrioritiser p, ComponentContext c) {
            return predicates;
        }
        @Override public boolean isGetPlayers(BuilderSupport s) { return false; }
        @Override public boolean isGetNPCs(BuilderSupport s) { return true; }
        @Override public boolean isExcludeOwnType(BuilderSupport s) { return false; }
        @Override public boolean isLockOnTarget(BuilderSupport s) { return false; }
        @Override public boolean isLockRebind(BuilderSupport s) { return false; }
        @Override public boolean isAutoUnlockTarget(BuilderSupport s) { return false; }
        @Override public boolean isOnlyLockedTarget(BuilderSupport s) { return false; }
        @Override public boolean isMultiTarget(BuilderSupport s) { return false; }
        @Override public boolean isUseProjectedDistance(BuilderSupport s) { return projected; }
        @Override public int getLockedTargetSlot(BuilderSupport s) { return SlotMapper.NO_SLOT; }
        @Override public int getIgnoredTargetSlot(BuilderSupport s) { return SlotMapper.NO_SLOT; }
        @Override public double getMinRange(BuilderSupport s) { return min; }
        @Override public double getRange(BuilderSupport s) { return 10; }
    }
}
