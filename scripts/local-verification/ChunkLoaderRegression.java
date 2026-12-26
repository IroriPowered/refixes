package cc.irori.refixes.service;

import static local.hyinit.verify.RegressionRunner.require;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class ChunkLoaderRegression {
    public static void main(String[] args) throws Exception {
        lifecycle();
        unreadableFilesKept();
        callbackShutdown();
        reloadWaitsForOldWriter();
        sectionBackoffPerY();
        System.out.println("ChunkLoaderRegression passed");
    }

    private static void lifecycle() throws Exception {
        Path directory = Files.createTempDirectory("chunkloader-regression");
        ChunkLoaderService service = service(directory);
        World world = new World("first");
        ChunkStore chunks = world.getChunkStore();
        service.addChunk(world, 3, -2, "kept", -9);
        world.drain();
        require(chunks.columns.size() == 1, "column request duplicated");
        WorldChunk column = new WorldChunk();
        Ref<ChunkStore> columnRef = new Ref<ChunkStore>().put(WorldChunk.getComponentType(), column);
        chunks.columns.getFirst().complete(columnRef);
        world.drain();
        require(
                column.keeps == 1 && chunks.sections.size() == ChunkUtil.HEIGHT_SECTIONS + 1,
                "column not acquired before its legacy and registered sections load");
        ChunkSection section = new ChunkSection(3, -9, -2);
        Ref<ChunkStore> ref = sectionRef(section);
        chunks.section(-9).complete(ref);
        world.drain();
        require(section.keeps == 1, "section not natively retained");
        ChunkSection legacy = new ChunkSection(3, 4, -2);
        chunks.section(4).complete(sectionRef(legacy));
        world.drain();
        require(legacy.keeps == 1, "legacy column section not retained");
        chunks.section(5).complete(null);
        world.drain();
        int requests = chunks.sections.size();
        world.onOwner(() -> {
            service.retainSections(chunks.getStore());
            service.retainSections(chunks.getStore());
        });
        require(chunks.sections.size() == requests, "absent or pending section requested again every tick");
        require(section.acquired == 1 && section.active >= 3, "residency confused with ticking");
        require(chunks.getStore().tickingRemovals >= 2, "NonTicking never removed");
        ChunkSection discovered = new ChunkSection(3, 200, -2);
        Ref<ChunkStore> discoveredRef = sectionRef(discovered);
        world.onOwner(() -> service.sectionAdded(chunks.getStore(), discoveredRef, discovered));
        require(discovered.keeps == 0, "unregistered section Y pinned");
        ChunkSection generated = new ChunkSection(3, 5, -2);
        Ref<ChunkStore> generatedRef = sectionRef(generated);
        world.onOwner(() -> service.sectionAdded(chunks.getStore(), generatedRef, generated));
        require(generated.keeps == 1, "section loaded after an absent result not retained");
        ChunkSection replacement = new ChunkSection(3, -9, -2);
        ref.put(ChunkSection.getComponentType(), replacement);
        world.onOwner(() -> service.retainSections(chunks.getStore()));
        require(section.keeps == 0 && replacement.keeps == 1, "component replacement leaked hold");
        long index = ChunkUtil.indexChunk(3, -2);
        service.removeChunk(world, 3, -2);
        service.addChunk(world, 3, -2, "pending", 0);
        world.drain();
        service.removeChunk(world, 3, -2);
        service.addChunk(world, 3, -2, "readded", 0);
        world.drain();
        require(replacement.keeps == 0 && legacy.keeps == 0, "removed registration kept its sections");
        WorldChunk staleColumn = new WorldChunk();
        chunks.columns.get(1).complete(new Ref<ChunkStore>().put(WorldChunk.getComponentType(), staleColumn));
        world.drain();
        require(staleColumn.keeps == 0, "stale column completion acquired a hold");
        WorldChunk currentColumn = new WorldChunk();
        chunks.columns.get(2).complete(new Ref<ChunkStore>().put(WorldChunk.getComponentType(), currentColumn));
        world.drain();
        require(currentColumn.keeps == 1, "new registration did not acquire column");
        ChunkSection readded = new ChunkSection(3, 0, -2);
        var pendingSection = chunks.section(0);
        pendingSection.complete(sectionRef(readded));
        world.drain();
        require(readded.keeps == 1 && replacement.keeps == 0, "re-added registration did not hold only its sections");
        pendingSection = chunks.section(1);
        service.unloadWorld(world);
        world.drain();
        require(
                currentColumn.keeps == 0
                        && replacement.keeps == 0
                        && discovered.keeps == 0
                        && readded.keeps == 0
                        && generated.keeps == 0,
                "world unload leaked native holds");
        ChunkSection late = new ChunkSection(3, 1, -2);
        pendingSection.complete(sectionRef(late));
        world.drain();
        require(late.keeps == 0, "late completion after unload retained section");
        World next = new World("first");
        service.loadWorld(next);
        next.drain();
        WorldChunk lastColumn = new WorldChunk();
        next.getChunkStore().columns.getFirst().complete(new Ref<ChunkStore>().put(WorldChunk.getComponentType(), lastColumn));
        next.drain();
        require(lastColumn.keeps == 1, "world replacement failed");
        World replacementWorld = new World("first");
        service.loadWorld(replacementWorld);
        require(lastColumn.keeps == 0, "live world replacement did not release old world");
        replacementWorld.drain();
        WorldChunk finalColumn = new WorldChunk();
        replacementWorld.getChunkStore().columns.getFirst().complete(new Ref<ChunkStore>().put(WorldChunk.getComponentType(), finalColumn));
        replacementWorld.drain();
        require(finalColumn.keeps == 1, "replacement world did not acquire fresh hold");
        World failing = new World("failure");
        service.addChunk(failing, 1, 1, "retry", 0);
        failing.drain();
        failing.getChunkStore().columns.getFirst().completeExceptionally(new IllegalStateException("expected"));
        failing.drain();
        failing.onOwner(() -> service.retainSections(failing.getChunkStore().getStore()));
        require(failing.getChunkStore().columns.size() == 1, "failure retry was not throttled");
        Thread.sleep(1100);
        failing.onOwner(() -> service.retainSections(failing.getChunkStore().getStore()));
        require(failing.getChunkStore().columns.size() == 2, "failed request stayed permanently pending");
        service.shutdown(true);
        next.drain();
        require(finalColumn.keeps == 0, "shutdown leaked hold");
        String saved = Files.readString(directory.resolve("chunkloaders/first.json"));
        require(!saved.contains("200") && saved.contains("readded"), "shutdown did not flush the latest registrations");
        require(!saved.contains("kept"), "stale snapshot won");
        ChunkLoaderService restarted = service(directory);
        require("readded".equals(restarted.getKeptChunks("first").get(index)), "persisted registration not readable");
        restarted.shutdown(false);
    }

    private static void unreadableFilesKept() throws Exception {
        Path directory = Files.createTempDirectory("chunkloader-unreadable");
        Path files = Files.createDirectories(directory.resolve("chunkloaders"));
        String valid = "[{\"x\":7,\"z\":8,\"label\":\"kept\",\"sections\":[0]}]";
        for (String broken : List.of("[{\"x\":7,\"z\":", "", "[null]")) {
            Files.writeString(files.resolve("edited.json"), broken);
            Files.writeString(files.resolve("untouched.json"), broken);
            Files.writeString(files.resolve("valid.json"), valid);
            ChunkLoaderService service = service(directory);
            require("kept".equals(service.getKeptChunks("valid").get(ChunkUtil.indexChunk(7, 8))),
                    "a broken file stopped another world's chunk loaders from loading");
            service.addChunk(new World("edited"), 1, 1, "first", 0);
            service.addChunk(new World("edited"), 2, 2, "second", 0);
            service.addChunk(new World("valid"), 3, 3, "added", 0);
            service.shutdown(true);
            List<Path> kept = keptFiles(files);
            require(kept.size() == 1 && kept.getFirst().getFileName().toString().startsWith("edited.json.broken-"),
                    "expected one kept copy of the broken file: " + kept);
            require(Files.readString(kept.getFirst()).equals(broken), "the kept copy changed");
            require(Files.readString(files.resolve("untouched.json")).equals(broken), "an unedited broken file changed");
            ChunkLoaderService restarted = service(directory);
            require(restarted.getKeptChunks("edited").size() == 2, "the new registrations were not saved");
            require(restarted.getKeptChunks("valid").size() == 2, "a readable world lost registrations");
            restarted.shutdown(true);
            Files.delete(kept.getFirst());
            Files.delete(files.resolve("edited.json"));
        }
    }

    private static List<Path> keptFiles(Path files) throws IOException {
        try (var paths = Files.list(files)) {
            return paths.filter(path -> path.toString().contains(".broken-")).toList();
        }
    }

    private static void callbackShutdown() throws Exception {
        ChunkLoaderService service = service(Files.createTempDirectory("retained-callback-shutdown"));
        World world = new World("callback-shutdown");
        service.addChunk(world, 1, 2, "pending", 0);
        world.drain();
        CountDownLatch acquiring = new CountDownLatch(1);
        CountDownLatch finishAcquire = new CountDownLatch(1);
        WorldChunk column = new WorldChunk() {
            @Override
            public void addKeepLoaded() {
                super.addKeepLoaded();
                acquiring.countDown();
                try {
                    if (!finishAcquire.await(5, TimeUnit.SECONDS)) throw new AssertionError("acquisition never resumed");
                } catch (InterruptedException error) {
                    throw new AssertionError(error);
                }
            }
        };
        Ref<ChunkStore> ref = new Ref<ChunkStore>().put(WorldChunk.getComponentType(), column);
        CompletableFuture<Void> completion = CompletableFuture.runAsync(() -> world.onOwner(() -> world.getChunkStore().columns.getFirst().complete(ref)));
        require(acquiring.await(5, TimeUnit.SECONDS), "native acquisition never started");
        CountDownLatch shutdownStarted = new CountDownLatch(1);
        CompletableFuture<Void> shutdown = CompletableFuture.runAsync(() -> {shutdownStarted.countDown();service.shutdown(true);});
        try {
            require(shutdownStarted.await(5, TimeUnit.SECONDS), "shutdown never started");
            try {shutdown.get(200, TimeUnit.MILLISECONDS);} catch (TimeoutException expected) {}
        } finally {
            finishAcquire.countDown();
        }
        completion.get(5, TimeUnit.SECONDS);
        shutdown.get(5, TimeUnit.SECONDS);
        require(column.keeps == 0 && column.acquired == column.released, "owner-thread completion raced shutdown and leaked a native hold");
    }

    private static void reloadWaitsForOldWriter() throws Exception {
        Path directory = Files.createTempDirectory("chunkloader-reload");
        ChunkLoaderService old = service(directory);
        CountDownLatch writing = new CountDownLatch(1);
        CountDownLatch disk = new CountDownLatch(1);
        Method write = ChunkLoaderService.class.getDeclaredMethod("writeSnapshot", String.class, List.class);
        write.setAccessible(true);
        Field persistence = ChunkLoaderService.class.getDeclaredField("persistence");
        persistence.setAccessible(true);
        ((CoalescingPersistence<?>) persistence.get(old)).close();
        persistence.set(old, new CoalescingPersistence<List<?>>((world, snapshot) -> {
            writing.countDown();
            try {
                if (!disk.await(60, TimeUnit.SECONDS)) throw new IOException("disk never resumed");
                write.invoke(old, world, snapshot);
            } catch (InterruptedException | ReflectiveOperationException error) {
                throw new IOException(error);
            }
        }));
        old.addChunk(new World("reloaded"), 1, 1, "old", 0);
        require(writing.await(5, TimeUnit.SECONDS), "old writer never started");
        CompletableFuture<Void> unload = CompletableFuture.runAsync(() -> old.shutdown(false));
        try {
            unload.get(31, TimeUnit.SECONDS);
            throw new AssertionError("plugin reload returned while the old chunk loader writer still owned the files");
        } catch (TimeoutException expected) {
        } finally {
            disk.countDown();
        }
        unload.get(5, TimeUnit.SECONDS);
        ChunkLoaderService next = service(directory);
        require("old".equals(next.getKeptChunks("reloaded").get(ChunkUtil.indexChunk(1, 1))),
                "the reloaded chunk loader did not read the old instance's last save");
        next.addChunk(new World("reloaded"), 2, 2, "new", 0);
        next.shutdown(false);
        String saved = Files.readString(directory.resolve("chunkloaders/reloaded.json"));
        require(saved.contains("\"old\"") && saved.contains("\"new\""),
                "the old chunk loader writer replaced the reloaded instance's registrations: " + saved);
    }

    private static void sectionBackoffPerY() throws Exception {
        ChunkLoaderService service = service(Files.createTempDirectory("chunkloader-section-backoff"));
        World world = new World("section-backoff");
        ChunkStore chunks = world.getChunkStore();
        service.addChunk(world, 5, 5, "backoff", 0);
        world.drain();
        chunks.columns.getFirst().complete(new Ref<ChunkStore>().put(WorldChunk.getComponentType(), new WorldChunk()));
        world.drain();
        require(chunks.sections.size() == ChunkUtil.HEIGHT_SECTIONS, "column sections not requested");
        for (int y = 0; y < ChunkUtil.HEIGHT_SECTIONS; y++) {
            chunks.section(y).completeExceptionally(new IllegalStateException("expected"));
        }
        world.drain();
        int requests = chunks.sections.size();
        world.onOwner(() -> service.retainSections(chunks.getStore()));
        require(chunks.sections.size() == requests, "failed sections retried without backoff");
        Thread.sleep(1100);
        world.onOwner(() -> service.retainSections(chunks.getStore()));
        require(chunks.sections.size() == requests + ChunkUtil.HEIGHT_SECTIONS,
                "sections that failed in the same tick waited longer than one first retry: "
                        + (chunks.sections.size() - requests) + " of " + ChunkUtil.HEIGHT_SECTIONS + " retried");
        chunks.section(3).completeExceptionally(new IllegalStateException("expected"));
        ChunkSection four = new ChunkSection(5, 4, 5);
        chunks.section(4).complete(sectionRef(four));
        world.drain();
        require(four.keeps == 1, "loaded sibling section not retained");
        requests = chunks.sections.size();
        world.onOwner(() -> service.retainSections(chunks.getStore()));
        require(chunks.sections.size() == requests, "a sibling section that loaded ended the backoff of a section that still fails");
        service.shutdown(true);
    }

    private static ChunkLoaderService service(Path directory) {
        return new ChunkLoaderService(directory);
    }

    private static Ref<ChunkStore> sectionRef(ChunkSection section) {
        return new Ref<ChunkStore>().put(ChunkSection.getComponentType(), section);
    }
}
