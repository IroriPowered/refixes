package local.hyinit.verify;

import cc.irori.refixes.early.util.ExistingTerrainMap;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.iterator.CircleSpiralIterator;
import com.hypixel.hytale.math.shape.Box2D;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.packets.worldmap.MapChunk;
import com.hypixel.hytale.protocol.packets.worldmap.MapImage;
import com.hypixel.hytale.protocol.packets.worldmap.UpdateWorldMapSettings;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldMapTracker;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EmptyCubicChunkLoader;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.VoidWorldGenProvider;
import com.hypixel.hytale.server.core.universe.world.worldmap.WorldMapManager;
import com.hypixel.hytale.server.core.universe.world.worldmap.WorldMapSettings;
import com.hypixel.hytale.server.core.universe.world.worldmap.provider.chunk.ImageBuilder;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

final class WorldMapRetryRegression {
    private static final long SECOND = 1_000_000_000L;
    private static final long TILE = ChunkUtil.indexChunk(0, 0);
    private static final MapImage OLD = new MapImage(1, 1, new int[]{1}, (byte) 0, new byte[0]);
    private static final MapImage NEW = new MapImage(1, 1, new int[]{2}, (byte) 0, new byte[0]);

    private final ExistingTerrainMap terrain = new ExistingTerrainMap();
    private final ChunkStore store;
    private final List<MapChunk> sent = new ArrayList<>();
    private final Object tracker;
    private final Object batch;
    private final Class<?> delivery;

    static void run() throws Exception {
        var test = new WorldMapRetryRegression();
        test.replacement();
        test.progress();
        test.pending();
        missedNeighbor();
        test.stalled();
        System.out.println("[LocalVerify] Existing terrain map retry regression PASS");
    }

    private WorldMapRetryRegression() throws Exception {
        var ecs = SectionBackoffRegression.fixtureStore();
        store = ecs.getExternalData();
        Object chunks = SectionBackoffRegression.fieldValue(ChunkGrid.class, store, "chunks");
        Method put = chunks.getClass().getMethod("put", long.class, Object.class);
        var state = Class.forName(ChunkGrid.class.getName() + "$ChunkLoadState").getDeclaredConstructor(long.class);
        state.setAccessible(true);
        int ref = 0;
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                long index = ChunkUtil.indexChunk(x, z);
                Object column = state.newInstance(index);
                SectionBackoffRegression.setDeclared(column.getClass().getSuperclass(), column, "reference", new Ref<>(ecs, ref++));
                put.invoke(chunks, index, column);
            }
        }
        var type = Class.forName(WorldMapTracker.class.getPackageName() + ".WorldMapImageTracker");
        delivery = Class.forName(type.getName() + "$ImageDelivery");
        var constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        tracker = constructor.newInstance();
        var batchType = Class.forName(WorldMapTracker.class.getName() + "$ImageUpdateBatch");
        var create = batchType.getDeclaredConstructor(Consumer.class);
        create.setAccessible(true);
        batch = create.newInstance((Consumer<List<MapChunk>>) sent::addAll);
    }

    private void replacement() throws Exception {
        store.setLoader(EmptyCubicChunkLoader.INSTANCE);
        store.setGenerator(new VoidWorldGenProvider.VoidWorldGen());
        method(tracker, "reload", LongSet.class).invoke(tracker, LongSet.of(TILE));
        tick(-8 * SECOND, 0, index -> CompletableFuture.completedFuture(OLD));
        require(sent.size() == 1 && sent.getFirst().image == OLD, "initial image was not delivered");
        method(tracker, "refresh", LongSet.class, delivery).invoke(tracker, LongSet.of(TILE), batch);
        var missing = new CompletableFuture<MapImage>();
        int[] requests = {0};
        LongFunction<CompletableFuture<MapImage>> render = index -> ++requests[0] == 1
                ? missing : CompletableFuture.completedFuture(NEW);
        tick(-7 * SECOND, 0, render);
        missing.complete(null);
        for (int i = -6; i <= 8; i++) tick(i * SECOND, 0, render);
        require(requests[0] == 1 && sent.size() == 1 && loaded(TILE),
                "null reload evicted the old image or repeatedly rendered unavailable terrain");

        tick(9 * SECOND, 0, render);
        tick(10 * SECOND, 0, render);
        require(requests[0] == 2 && sent.size() == 2 && sent.getLast().image == NEW && loaded(TILE),
                "the client must receive exactly one fresh image once the retry is due");
    }

    private void progress() throws Exception {
        method(tracker, "clear").invoke(tracker);
        var spiral = new CircleSpiralIterator();
        var scan = WorldMapTracker.class.getDeclaredMethod("scanImages", CircleSpiralIterator.class,
                tracker.getClass(), int.class, LongFunction.class, delivery);
        scan.setAccessible(true);
        long outer = ChunkUtil.indexChunk(5, 0);
        LongSet attempted = new LongOpenHashSet();
        var delayed = new CompletableFuture<MapImage>();
        LongFunction<CompletableFuture<MapImage>> render = index -> {
            require(attempted.add(index), "restarted scan retried stalled terrain before reaching the edge");
            if (index == TILE) return delayed;
            return CompletableFuture.completedFuture(index == outer ? NEW : null);
        };
        for (int i = 0; i < 6; i++) {
            tick(11 * SECOND + i, 0, render);
            spiral.init(0, 0, 5);
            scan.invoke(null, spiral, tracker, 20, terrain, batch);
            if (i == 0) delayed.complete(null);
        }
        require(loaded(outer), "stalled inner tiles starved a renderable outer tile");
        LongSet retried = new LongOpenHashSet();
        LongFunction<CompletableFuture<MapImage>> stalled = index -> {
            require(retried.add(index), "two reload passes retried the same tile");
            return CompletableFuture.completedFuture(null);
        };
        tick(42 * SECOND, 0, stalled);
        require(retried.size() == 20 && retried.longStream().anyMatch(WorldMapRetryRegression::near)
                && retried.longStream().anyMatch(index -> !near(index)), "near or far work monopolized the reload budget");
        for (int i = 1; i <= 4; i++) tick(42 * SECOND + i, 0, stalled);
        attempted.remove(outer);
        require(retried.equals(attempted), "due tiles failed to advance within bounded reload passes");

        long approach = ChunkUtil.indexChunk(-5, 0);
        method(tracker, "unloadOutside", LongPredicate.class, LongConsumer.class).invoke(tracker,
                (LongPredicate) index -> index == approach, (LongConsumer) index -> require(index == outer, "unloaded a blank tile"));
        tick(43 * SECOND, -5, index -> {
            require(index == approach, "retried terrain outside the view");
            return CompletableFuture.completedFuture(NEW);
        });
        require(loaded(approach), "entering reach did not expedite the far tile");
    }

    private void pending() throws Exception {
        method(tracker, "reload", LongSet.class).invoke(tracker, LongSet.of(TILE));
        var shared = new CompletableFuture<MapImage>();
        tick(44 * SECOND, 0, index -> shared);
        tick(105 * SECOND, 0, index -> shared);
        tick(106 * SECOND, 0, index -> { throw new AssertionError("expired render restarted in the same pass"); });
        require(!shared.isDone() && terrain.isWaiting(TILE), "expiry must release the slot, not cancel the shared render");
        method(tracker, "refresh", LongSet.class, delivery).invoke(tracker, LongSet.of(TILE), batch);
        tick(107 * SECOND, 0, index -> CompletableFuture.completedFuture(NEW));
        require(loaded(TILE), "explicit refresh did not expedite a waiting replacement");
        int count = sent.size();
        shared.complete(OLD);
        tick(108 * SECOND, 0, index -> CompletableFuture.completedFuture(OLD));
        require(sent.size() == count, "late completion overwrote the new image");
        var failed = terrain.use(index -> { throw new IllegalStateException("dispatch"); }).apply(TILE);
        require(failed.isCompletedExceptionally(), "synchronous render failure stranded a pending request");
        method(tracker, "reload", LongSet.class).invoke(tracker, LongSet.of(TILE));
        tick(109 * SECOND, 0, index -> CompletableFuture.completedFuture(null));
        method(tracker, "clear").invoke(tracker);
        tick(145 * SECOND, 0, index -> { throw new AssertionError("clear resurrected a deferred tile"); });

        method(tracker, "reload", LongSet.class).invoke(tracker, LongSet.of(TILE));
        int[] attempts = {0};
        var first = new CompletableFuture<MapImage>();
        LongFunction<CompletableFuture<MapImage>> failures = index -> ++attempts[0] == 1
                ? first : CompletableFuture.failedFuture(new IllegalStateException("render"));
        tick(146 * SECOND, 0, failures);
        first.cancel(false);
        tick(147 * SECOND, 0, failures);
        require(attempts[0] == 1, "cancelled reload dispatched twice in one tick");
        for (int i = 148; i <= 152; i++) tick(i * SECOND, 0, failures);
        require(attempts[0] == 3 && !terrain.isWaiting(TILE), "native render failure limit did not hold");
    }

    private static void missedNeighbor() throws Exception {
        World world = SectionBackoffRegression.setupPhaseWorld();
        var player = SectionBackoffRegression.allocate(PlayerRef.class);
        var map = SectionBackoffRegression.allocate(WorldMapTracker.class);
        SectionBackoffRegression.setDeclared(WorldMapTracker.class, map, "requestedImages", LongSet.of(TILE));
        SectionBackoffRegression.setDeclared(PlayerRef.class, player, "worldMapTracker", map);
        SectionBackoffRegression.setDeclared(World.class, world, "playerRefs", List.of(player));
        var settings = new WorldMapSettings(null, 1, 1, 1, 10, new UpdateWorldMapSettings());
        var manager = new WorldMapManager(world) {
            @Override public WorldMapSettings getWorldMapSettings() { return settings; }
        };
        SectionBackoffRegression.setDeclared(World.class, world, "worldMapManager", manager);
        var builder = new ImageBuilder(TILE, 16, 16, world);
        var finish = method(builder, "lambda$sampleNeighborsSync$8", AtomicBoolean.class, Void.class);
        require(finish.invoke(builder, new AtomicBoolean(false), null) == builder, "lost a complete tile");
        require(finish.invoke(builder, new AtomicBoolean(true), null) == null,
                "a requested tile with a vanished neighbor would cache incomplete edge shading");
        SectionBackoffRegression.setDeclared(WorldMapSettings.class, settings, "worldMapArea", new Box2D(-1, -1, 1, 1));
        require(finish.invoke(builder, new AtomicBoolean(true), null) == builder, "changed a fixed-area map");
        SectionBackoffRegression.setDeclared(WorldMapTracker.class, map, "requestedImages", LongSet.of());
        require(finish.invoke(builder, new AtomicBoolean(true), null) == null, "revived a cancelled fixed-area render");
    }

    private void stalled() throws Exception {
        method(tracker, "clear").invoke(tracker);
        method(tracker, "reload", LongSet.class).invoke(tracker, LongSet.of(TILE));
        var shared = new CompletableFuture<MapImage>();
        var observer = shared.copy();
        int original = shared.getNumberOfDependents();
        int[] attempts = {0};
        int delivered = sent.size();
        LongFunction<CompletableFuture<MapImage>> render = index -> {
            attempts[0]++;
            return shared;
        };
        for (int i = 0; i < 4; i++) {
            long start = (200 + 80L * i) * SECOND;
            tick(start, 0, render);
            tick(start + 61 * SECOND, 0, render);
            tick(start + 62 * SECOND, 0, render);
            require(attempts[0] == i + 1 && terrain.isWaiting(TILE), "timed-out tile did not rejoin the retry queue");
        }
        method(tracker, "clear").invoke(tracker);
        int retained = shared.getNumberOfDependents() - original;
        require(retained == 0, "stalled render retained " + retained + " expired requests after clear");
        require(shared.complete(NEW) && observer.join() == NEW, "a tracker timeout cancelled another player's image");
        tick(540 * SECOND, 0, render);
        require(sent.size() == delivered && attempts[0] == 4, "stale image arrived after clear");
    }

    private void tick(long now, int x, LongFunction<CompletableFuture<MapImage>> render) throws Exception {
        terrain.beginTick(store, x, 0, 5, now);
        method(tracker, "processReadyImages", delivery).invoke(tracker, batch);
        method(tracker, "processReloads", int.class, LongFunction.class, delivery)
                .invoke(tracker, 20, terrain.use(render), batch);
        method(tracker, "requestedIndices").invoke(tracker);
        method(batch, "flush").invoke(batch);
    }

    private boolean loaded(long index) throws Exception {
        return (boolean) method(tracker, "isLoaded", long.class).invoke(tracker, index);
    }

    private static boolean near(long index) {
        int x = ChunkUtil.xOfChunkIndex(index);
        int z = ChunkUtil.zOfChunkIndex(index);
        return x * x + z * z <= 12;
    }

    private static Method method(Object target, String name, Class<?>... types) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method;
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
