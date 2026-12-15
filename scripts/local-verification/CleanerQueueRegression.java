package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.config.impl.UnknownBlockCleanerConfig;
import cc.irori.refixes.listener.UnknownBlockCleaner;
import cc.irori.refixes.listener.UnknownBlockCleaner.SectionAddedSystem;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ComponentRegistry;
import com.hypixel.hytale.component.EmptyResourceStorage;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.modules.LegacyModule;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

public final class CleanerQueueRegression {
    private static final Map<String, World> worlds = new HashMap<>();
    private static final ComponentRegistry<ChunkStore> registry = new ComponentRegistry<>();
    private static long generation;
    private static Method drain;

    public static void main(String[] args) throws Exception {
        Universe previous = Universe.get();
        LegacyModule previousLegacy = LegacyModule.get();
        var config = UnknownBlockCleanerConfig.get();
        int budget = config.getValue(UnknownBlockCleanerConfig.BUDGET_MS);
        try {
            Universe universe = allocate(Universe.class);
            field(Universe.class, "worlds").set(universe, worlds);
            field(Universe.class, "instance").set(null, universe);
            LegacyModule legacy = allocate(LegacyModule.class);
            field(LegacyModule.class, "instance").set(null, legacy);
            field(LegacyModule.class, "chunkSectionComponentType").set(legacy,
                    registry.registerComponent(ChunkSection.class, () -> new ChunkSection(null, 0, 0, 0, false)));
            field(LegacyModule.class, "blockSectionComponentType").set(legacy,
                    registry.registerComponent(ObservedSection.class, ObservedSection::new));
            field(LegacyModule.class, "blockComponentSectionComponentType").set(legacy,
                    registry.registerComponent(BlockComponentSection.class, BlockComponentSection::new));
            drain = UnknownBlockCleaner.class.getDeclaredMethod("drainQueue", long.class);
            drain.setAccessible(true);
            start();
            registry.registerSystem(system());
            burst(config);
            rejectionAndRemoval();
            restart();
            require(pending().isEmpty(), "completed work retained a world");
            System.out.println("CleanerQueueRegression PASS");
        } finally {
            UnknownBlockCleaner.shutdown();
            config.setValue(UnknownBlockCleanerConfig.BUDGET_MS, budget);
            registry.shutdown();
            worlds.clear();
            field(Universe.class, "instance").set(null, previous);
            field(LegacyModule.class, "instance").set(null, previousLegacy);
        }
    }

    private static void burst(UnknownBlockCleanerConfig config) throws Exception {
        Fixture delayed = new Fixture("Delayed");
        Fixture ready = new Fixture("Ready");
        config.setValue(UnknownBlockCleanerConfig.BUDGET_MS, 1);
        delayed.add(0, () -> {
            delayed.add(256);
            tick();
            require(delayed.tasks.isEmpty(), "a running drain was scheduled twice");
            long start = System.nanoTime();
            while (System.nanoTime() - start < TimeUnit.MILLISECONDS.toNanos(2)) Thread.onSpinWait();
        });
        tick();
        Ref<ChunkStore> stale = delayed.add(-1);
        for (int i = 1; i < 256; i++) {
            delayed.add(i);
            tick();
        }
        delayed.store.removeEntity(stale, RemoveReason.REMOVE);
        ready.add(7);
        tick();
        require(delayed.tasks.size() == 1, "a delayed world accumulated multiple drains");
        ready.runOne();
        require(ready.visited.equals(List.of(7)), "a delayed world starved another world");
        delayed.runOne();
        require(delayed.visited.equals(List.of(0)), "a drain exceeded its section budget");
        config.setValue(UnknownBlockCleanerConfig.BUDGET_MS, 60_000);
        delayed.add(257);
        tick();
        delayed.runOne();
        require(delayed.visited.equals(IntStream.rangeClosed(0, 257).boxed().toList()),
                "a stale reference, late arrival or budget stop lost, duplicated or reordered valid work");
        require(pending().isEmpty(), "empty queues retained worlds");
    }

    private static void rejectionAndRemoval() throws Exception {
        Fixture retry = new Fixture("Retry");
        retry.accepting.set(false);
        retry.add(1);
        tick();
        retry.accepting.set(true);
        retry.add(2);
        tick();
        retry.runOne();
        require(retry.visited.equals(List.of(1, 2)), "a rejected post lost work or stranded the drain claim");

        Fixture old = new Fixture("Arena");
        old.add(3);
        tick();
        Fixture replacement = new Fixture("Arena");
        replacement.add(4);
        tick();
        old.runOne();
        require(old.visited.isEmpty() && replacement.visited.isEmpty(), "a stale drain crossed world ownership");
        replacement.runOne();
        require(replacement.visited.equals(List.of(4)), "a replacement lost its own work");
        replacement.add(5);
        tick();
        replacement.alive.set(false);
        replacement.tasks.clear();
        tick();
        require(pending().isEmpty(), "a discarded task pinned its dead world");
    }

    private static void restart() throws Exception {
        Fixture fixture = new Fixture("Restart");
        Ref<ChunkStore> ref = fixture.add(8);
        tick();
        UnknownBlockCleaner.shutdown();
        require(pending().isEmpty(), "shutdown retained work");
        start();
        fixture.add(9);
        system().onEntityAdded(ref, AddReason.SPAWN, fixture.store, null);
        tick();
        fixture.tasks.removeFirst().run();
        require(fixture.visited.isEmpty(), "an old generation ran after shutdown");
        tick();
        fixture.runOne();
        require(fixture.visited.equals(List.of(8)), "a stale producer or callback disturbed the current generation");
    }

    private static final class ObservedSection extends BlockSection {
        Runnable observed;

        @Override public boolean isSolidAir() {
            observed.run();
            return super.isSolidAir();
        }
    }

    private static final class Fixture {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        final List<Integer> visited = new ArrayList<>();
        final AtomicBoolean accepting = new AtomicBoolean(true);
        final AtomicBoolean alive = new AtomicBoolean(true);
        final Store<ChunkStore> store;

        Fixture(String name) throws Exception {
            World world = allocate(World.class);
            field(World.class, "name").set(world, name);
            field(World.class, "alive").set(world, alive);
            field(World.class, "acceptingTasks").set(world, accepting);
            field(World.class, "taskQueue").set(world, tasks);
            worlds.put(name.toLowerCase(Locale.ROOT), world);
            store = registry.addStore(new ChunkStore(world), EmptyResourceStorage.get());
        }

        Ref<ChunkStore> add(int id) {
            return add(id, null);
        }

        Ref<ChunkStore> add(int id, Runnable duringScan) {
            var holder = registry.newHolder();
            holder.addComponent(ChunkSection.getComponentType(), new ChunkSection(null, id, 0, 0, false));
            ObservedSection blocks = new ObservedSection();
            blocks.observed = () -> {
                visited.add(id);
                if (duringScan != null) duringScan.run();
            };
            holder.addComponent(BlockSection.getComponentType(), blocks);
            return store.addEntity(holder, AddReason.SPAWN);
        }

        void runOne() {
            require(tasks.size() == 1, "expected one world drain, got " + tasks.size());
            tasks.removeFirst().run();
            require(tasks.isEmpty(), "a drain reposted without waiting for the next interval");
        }
    }

    private static void tick() {
        try {
            drain.invoke(null, generation);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void start() throws Exception {
        generation = field(UnknownBlockCleaner.class, "generation").getLong(null);
        field(UnknownBlockCleaner.class, "running").setBoolean(null, true);
    }

    private static SectionAddedSystem system() throws Exception {
        var ctor = SectionAddedSystem.class.getDeclaredConstructor(long.class);
        ctor.setAccessible(true);
        return ctor.newInstance(generation);
    }

    private static Map<?, ?> pending() throws Exception {
        return (Map<?, ?>) field(UnknownBlockCleaner.class, "pendingSections").get(null);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        return type.cast(unsafe.getMethod("allocateInstance", Class.class).invoke(field(unsafe, "theUnsafe").get(null), type));
    }
}
