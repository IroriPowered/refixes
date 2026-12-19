package cc.irori.refixes.early.util;

import cc.irori.refixes.early.accessor.ExistingTerrainAccess;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.packets.worldmap.MapImage;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

public final class ExistingTerrainMap implements LongFunction<CompletableFuture<MapImage>> {
    private static final long NEAR_RETRY_NANOS = 2_000_000_000L;
    private static final long RENDER_RETRY_NANOS = 15_000_000_000L;
    private static final long FAR_RETRY_NANOS = 30_000_000_000L;
    private static final long CHECK_NANOS = 500_000_000L;
    private static final long REQUEST_TIMEOUT_NANOS = 60_000_000_000L;
    private static final int MAX_RECHECKS = 32;
    private static final int FAR_RESERVE = 4;

    private final Long2ObjectOpenHashMap<Retry> waiting = new Long2ObjectOpenHashMap<>();
    private final TreeSet<Retry> near = new TreeSet<>();
    private final TreeSet<Retry> far = new TreeSet<>();
    private boolean farTurn;
    private ChunkStore store;
    private LongFunction<CompletableFuture<MapImage>> images;
    private int centreX;
    private int centreZ;
    private int viewRadius;
    private long now;

    public void beginTick(ChunkStore store, int x, int z, int radius, long now) {
        this.store = store;
        this.now = now;
        if (x == centreX && z == centreZ && radius == viewRadius) return;
        centreX = x;
        centreZ = z;
        viewRadius = radius;
        if (waiting.isEmpty()) return;
        for (Retry retry : waiting.values()) {
            boolean close = isNear(retry.index);
            if (retry.close == close) continue;
            queue(retry).remove(retry);
            retry.close = close;
            retry.nextCheck = close ? now : now + FAR_RETRY_NANOS;
            queue(retry).add(retry);
        }
    }

    private TreeSet<Retry> queue(Retry retry) {
        return retry.close ? near : far;
    }

    public ExistingTerrainMap use(LongFunction<CompletableFuture<MapImage>> images) {
        this.images = images;
        return this;
    }

    @Override
    public CompletableFuture<MapImage> apply(long index) {
        if (PatchCounters.ENABLED) PatchCounters.WORLD_MAP_EXISTING_TERRAIN.countReached();
        Request request = new Request(now);
        try {
            request.probe = terrainPresent((ExistingTerrainAccess) store, index);
            advance(index, request);
        } catch (RuntimeException failure) {
            request.completeExceptionally(failure);
        }
        return request;
    }

    public void recheck(LongSet reloads, int maxRequests) {
        if (waiting.isEmpty()) return;
        int free = Math.min(MAX_RECHECKS, maxRequests - reloads.size());
        if (free <= 0) return;
        int reserved = Math.min(FAR_RESERVE, free / 2);
        if (free == 1) {
            farTurn = !farTurn;
            if (farTurn) reserved = 1;
        }
        int sent = promote(far, reloads, reserved);
        sent += promote(near, reloads, free - sent);
        if (sent < free) promote(far, reloads, free - sent);
    }

    private int promote(TreeSet<Retry> queue, LongSet reloads, int budget) {
        int sent = 0;
        while (sent < budget && !queue.isEmpty()) {
            Retry retry = queue.first();
            if (now - retry.nextCheck < 0) break;
            queue.pollFirst();
            waiting.remove(retry.index);
            reloads.add(retry.index);
            sent++;
        }
        return sent;
    }

    public boolean isWaiting(long index) {
        return waiting.containsKey(index);
    }

    public boolean advance(long index, CompletableFuture<MapImage> future) {
        if (!(future instanceof Request request)) return true;
        if (request.isDone()) return request.probed;
        if (now - request.started >= REQUEST_TIMEOUT_NANOS) {
            request.probe = null;
            request.image = null;
            request.complete(null);
            return false;
        }
        if (request.probed || !request.probe.isDone()) return request.probed;
        try {
            if (request.probe.getNow(false)) {
                request.probed = true;
                request.image = images.apply(index);
            } else {
                request.complete(null);
            }
        } catch (RuntimeException failure) {
            request.completeExceptionally(failure);
        }
        request.probe = null;
        return request.probed;
    }

    public boolean settleMissing(long index, CompletableFuture<MapImage> future) {
        if (!(future instanceof Request request)) return false;
        if (PatchCounters.ENABLED) PatchCounters.WORLD_MAP_EXISTING_TERRAIN.countEffect();
        boolean close = isNear(index);
        long delay = !close ? FAR_RETRY_NANOS : request.probed ? RENDER_RETRY_NANOS : NEAR_RETRY_NANOS;
        park(new Retry(index, close, now + delay));
        return true;
    }

    public void deferFailure(long index) {
        park(new Retry(index, isNear(index), now + CHECK_NANOS));
    }

    private void park(Retry retry) {
        waiting.put(retry.index, retry);
        queue(retry).add(retry);
    }

    public void retain(LongPredicate visible) {
        if (waiting.isEmpty()) return;
        var it = waiting.values().iterator();
        while (it.hasNext()) {
            Retry retry = it.next();
            if (visible.test(retry.index)) continue;
            it.remove();
            queue(retry).remove(retry);
        }
    }

    public void forget(LongSet indices) {
        if (waiting.isEmpty()) return;
        LongIterator iterator = indices.iterator();
        while (iterator.hasNext()) {
            long index = iterator.nextLong();
            Retry retry = waiting.remove(index);
            if (retry != null) queue(retry).remove(retry);
        }
    }

    public void clear() {
        waiting.clear();
        near.clear();
        far.clear();
        store = null;
        images = null;
    }

    private boolean isNear(long index) {
        double dx = (double) ChunkUtil.xOfChunkIndex(index) - centreX;
        double dz = (double) ChunkUtil.zOfChunkIndex(index) - centreZ;
        long reach = Math.max(0, 2L * viewRadius - 3);
        return 4 * (dx * dx + dz * dz) <= reach * reach;
    }

    private static CompletableFuture<Boolean> terrainPresent(ExistingTerrainAccess terrain, long index) {
        return terrain.refixes$getExistingChunk(index).thenCompose(centre -> {
            if (centre == null || !centre.isValid()) return CompletableFuture.completedFuture(false);
            int x = ChunkUtil.xOfChunkIndex(index);
            int z = ChunkUtil.zOfChunkIndex(index);
            CompletableFuture<Boolean> present = CompletableFuture.completedFuture(true);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    var neighbour = terrain.refixes$getExistingChunk(ChunkUtil.indexChunk(x + dx, z + dz));
                    if (neighbour.isDone()) {
                        var reference = neighbour.getNow(null);
                        if (reference == null || !reference.isValid()) return CompletableFuture.completedFuture(false);
                    } else {
                        present = present.thenCombine(
                                neighbour, (found, reference) -> found && reference != null && reference.isValid());
                    }
                }
            }
            return present;
        });
    }

    private static final class Retry implements Comparable<Retry> {
        private final long index;
        private boolean close;
        private long nextCheck;

        private Retry(long index, boolean close, long nextCheck) {
            this.index = index;
            this.close = close;
            this.nextCheck = nextCheck;
        }

        @Override
        public int compareTo(Retry other) {
            int order = Long.compare(nextCheck - other.nextCheck, 0);
            return order != 0 ? order : Long.compare(index, other.index);
        }
    }

    private static final class Request extends CompletableFuture<MapImage> {
        private final long started;
        private CompletableFuture<Boolean> probe;
        private CompletableFuture<MapImage> image;
        private boolean probed;

        private Request(long started) {
            this.started = started;
        }

        @Override
        public boolean isDone() {
            if (image != null && image.isDone()) {
                var ready = image;
                image = null;
                try {
                    complete(ready.getNow(null));
                } catch (java.util.concurrent.CompletionException
                        | java.util.concurrent.CancellationException failure) {
                    completeExceptionally(failure);
                }
            }
            return super.isDone();
        }
    }
}
