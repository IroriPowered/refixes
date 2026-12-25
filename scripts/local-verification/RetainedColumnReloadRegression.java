package local.hyinit.verify;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.data.Int3ObjectOpenHashMap;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.entity.Dirty;
import com.hypixel.hytale.server.core.entity.EntitySavingSystem;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.chunk.ChunkColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkLightData;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.EntitySection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.PendingSpawnSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.universe.world.storage.IChunkLoader;
import com.hypixel.hytale.server.core.universe.world.storage.IChunkSaver;
import com.hypixel.hytale.server.core.universe.world.storage.Savable;
import com.hypixel.hytale.server.core.universe.world.storage.component.ChunkSavingSystems;
import com.hypixel.hytale.server.core.universe.world.storage.component.SectionSavingSystem;
import com.hypixel.hytale.server.core.universe.world.storage.provider.RocksDbChunkStorageProvider;
import com.hypixel.hytale.server.core.universe.world.worldgen.IWorldGen;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class RetainedColumnReloadRegression {
    private static final String WORLD = "refixes-retained-column-reload";
    private static final int X = 40, Z = 40;
    private static final long WAIT_SECONDS = 120;
    private static volatile InstallProbe active;

    private RetainedColumnReloadRegression() {}

    public static String run() throws Exception {
        boolean v08 = cc.irori.refixes.version.HytaleVersions.running().startsWith("0.8.");
        if (v08 && !cc.irori.refixes.early.EarlyOptions.isMixinEnabled("MixinReadOnlySectionUnload")) {
            System.out.println("[LocalVerify] Retained column reload regression SKIPPED, ReadOnlyChunkUnload is off");
            return "skipped";
        }
        WorldConfig config = new WorldConfig();
        config.setCanSaveChunks(false);
        World world = Universe.get()
                .makeWorld(WORLD, Universe.get().validateWorldPath(WORLD), config)
                .get(120, TimeUnit.SECONDS);
        try {
            ChunkStore chunks = world.getChunkStore();
            long index = ChunkUtil.indexChunk(X, Z);
            chunks.getChunkReferenceAsync(index, GetChunkFlags.NONE).get(120, TimeUnit.SECONDS);
            setup(chunks.getLoader() instanceof IChunkLoader.Cubic, "the world's chunk loader is not cubic");
            setup(!(chunks.getGenerator() instanceof IWorldGen.Cubic), "the stock world generator is cubic");
            onThread(world, () -> {
                Ref<ChunkStore> column = chunks.getChunkReference(index);
                setup(column != null && column.isValid(), "the column must be loaded");
                chunks.getStore().getComponent(column, WorldChunk.getComponentType()).addKeepLoaded();
                return null;
            });
            int[][] generated = new int[ChunkUtil.HEIGHT_SECTIONS][];
            int solid = 0;
            for (int y = 0; y < ChunkUtil.HEIGHT_SECTIONS; y++) {
                generated[y] = blocks(world, chunks, chunks.getChunkSectionReferenceAsync(X, y, Z).get(120, TimeUnit.SECONDS));
                for (int block : generated[y]) if (block != 0) solid++;
            }
            setup(solid > 0, "the generated column has no blocks");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            while (true) {
                int resident = onThread(world, () -> {
                    setup(chunks.getChunkReference(index) != null, "the kept column unloaded");
                    int count = 0;
                    for (int y = 0; y < ChunkUtil.HEIGHT_SECTIONS; y++) {
                        if (chunks.getChunkSectionReference(X, y, Z) != null) count++;
                    }
                    return count;
                });
                if (resident == 0) break;
                if (System.nanoTime() > deadline) {
                    throw new AssertionError(resident + " sections of a column in a world that saves no chunks did not"
                            + " unload within " + WAIT_SECONDS + "s");
                }
                Thread.sleep(500);
            }
            StringBuilder lost = new StringBuilder();
            for (int y = 0; y < ChunkUtil.HEIGHT_SECTIONS; y++) {
                int[] reloaded = blocks(world, chunks, chunks.getChunkSectionReferenceAsync(X, y, Z).get(120, TimeUnit.SECONDS));
                int differ = 0;
                for (int i = 0; i < reloaded.length; i++) if (reloaded[i] != generated[y][i]) differ++;
                if (differ > 0) lost.append(" section ").append(y).append(": ").append(differ).append(" blocks");
            }
            require(lost.isEmpty(), "sections reloaded into a retained column lost their generated terrain:" + lost);
        } finally {
            Universe.get().removeWorld(WORLD);
        }
        if (v08) {
            writableRetry();
            savingTurnedOn();
        }
        System.out.println("[LocalVerify] Retained column reload regression PASS");
        return "generated terrain kept across section unload and reload";
    }

    private enum Edit { TERRAIN, ENTITY, CONTAINER, LIVE_SAVED, LIVE_DIRTY }

    private static final class InstallProbe {
        final int x;
        final Ref<ChunkStore> column;
        final int y;
        final Holder<ChunkStore> original;
        final int solid;
        final int container;
        final UUID entity;
        final int[] terrain;
        final RuntimeException failure = new RuntimeException("controlled section failure before ECS publication");
        int attempts;

        InstallProbe(int x, Ref<ChunkStore> column, int y, Holder<ChunkStore> original, int solid, int container,
                BlockSection blocks) {
            this.x = x;
            this.column = column;
            this.y = y;
            this.original = original;
            this.solid = solid;
            this.container = container;
            this.entity = new UUID(0x73656374696f6eL, x);

            blocks.invalidateLocalLight();
            blocks.setLocalLight(ChunkLightData.EMPTY.withChangeId(blocks.getLocalChangeCounter()));
            blocks.setGlobalLight(ChunkLightData.EMPTY.withChangeId(blocks.getGlobalChangeCounter()));

            var parked = EntityStore.REGISTRY.newHolder();
            parked.putComponent(UUIDComponent.getComponentType(), new UUIDComponent(entity));
            parked.ensureAndGetComponent(TransformComponent.getComponentType()).getPosition()
                    .set(ChunkUtil.minBlock(x) + 1.5, ChunkUtil.minBlock(y) + 1.5, ChunkUtil.minBlock(Z) + 1.5);
            original.ensureAndGetComponent(EntitySection.getComponentType()).loadEntityHolder(parked);
            var chest = ChunkStore.REGISTRY.newHolder();
            chest.ensureComponent(ItemContainerBlock.getComponentType());
            original.ensureAndGetComponent(BlockComponentSection.getComponentType()).storeBlockHolder(container, chest);
            this.terrain = copyBlocks(blocks);
        }

        void assertTerrain(BlockSection blocks, String phase) {
            require(blocks != null, phase + ": missing block data");
            for (int i = 0; i < terrain.length; i++) {
                if (blocks.get(i) != terrain[i]) throw new AssertionError(phase + ": wrong block at " + i);
            }
        }

        Holder<EntityStore> entityHolder(EntitySection entities) {
            require(entities != null && entities.getEntityHolders().size() == 1 && entities.getEntityReferences().isEmpty(),
                    "expected exactly one parked entity for " + entity);
            var holder = entities.getEntityHolders().getFirst();
            var uuid = holder.getComponent(UUIDComponent.getComponentType());
            require(uuid != null && entity.equals(uuid.getUuid()), "missing stashed entity " + entity);
            return holder;
        }

        ItemContainerBlock chest(BlockComponentSection components) {
            var holder = components == null ? null : components.getBlockHolder(container);
            var chest = holder == null ? null : holder.getComponent(ItemContainerBlock.getComponentType());
            require(chest != null, "missing stashed container");
            return chest;
        }

        void assertPayload(BlockSection blocks, EntitySection entities, BlockComponentSection components,
                Edit edit, String phase) {
            assertTerrain(blocks, phase);
            var transform = entityHolder(entities).getComponent(TransformComponent.getComponentType());
            boolean moved = edit == Edit.ENTITY || edit == Edit.LIVE_SAVED || edit == Edit.LIVE_DIRTY;
            require(transform != null && transform.getPosition().x() == ChunkUtil.minBlock(x) + (moved ? 2.5 : 1.5),
                    phase + ": wrong stashed entity position");
            require(chest(components).isStayOpenWhenEmpty() == (edit == Edit.CONTAINER), phase + ": wrong container state");
        }

        void assertPayload(Holder<ChunkStore> holder, Edit edit, String phase) {
            assertPayload(holder.getComponent(BlockSection.getComponentType()), holder.getComponent(EntitySection.getComponentType()),
                    holder.getComponent(BlockComponentSection.getComponentType()), edit, phase);
        }

        void assertPayload(Ref<ChunkStore> ref, Edit edit, String phase) {
            var store = ref.getStore();
            assertPayload(store.getComponent(ref, BlockSection.getComponentType()), store.getComponent(ref, EntitySection.getComponentType()),
                    store.getComponent(ref, BlockComponentSection.getComponentType()), edit, phase);
        }
    }

    public static void beforeSectionAdd(Store<?> store, Holder<ChunkStore> holder, AddReason reason) {
        InstallProbe probe = active;
        if (probe == null || store != probe.column.getStore()) return;
        ChunkSection section = holder.getComponent(ChunkSection.getComponentType());
        if (section == null || section.getChunkColumnReference() != probe.column || section.getY() != probe.y) return;
        int attempt = ++probe.attempts;
        require(reason == (attempt <= 2 ? AddReason.SPAWN : AddReason.LOAD),
                "unexpected section add reason on attempt " + attempt + ": " + reason);
        if (attempt == 1) {
            probe.entityHolder(holder.getComponent(EntitySection.getComponentType()))
                    .getComponent(TransformComponent.getComponentType()).getPosition().add(7, 0, 0);
            probe.chest(holder.getComponent(BlockComponentSection.getComponentType())).setStayOpenWhenEmpty(true);
            throw probe.failure;
        }
    }

    private static InstallProbe findGeneratedSection(ChunkStore chunks, Ref<ChunkStore> column, int x) {
        var store = chunks.getStore();
        store.getComponent(column, WorldChunk.getComponentType()).addKeepLoaded();
        var holders = store.getComponent(column, ChunkColumn.getComponentType()).getSectionHolders();
        setup(holders != null, "missing writable generated stash");
        for (int y = 0; y < holders.length; y++) {
            var holder = holders[y];
            if (holder == null || holder.getComponent(PendingSpawnSection.getComponentType()) == null) continue;
            var blocks = holder.getComponent(BlockSection.getComponentType());
            if (blocks == null) continue;
            var entities = holder.getComponent(EntitySection.getComponentType());
            if (entities != null && !entities.getEntityHolders().isEmpty()) continue;
            var components = holder.getComponent(BlockComponentSection.getComponentType());
            int solid = -1;
            for (int i = 0; i < ChunkUtil.SIZE_BLOCKS; i++) {
                if (blocks.get(i) == BlockType.EMPTY_ID || (components != null && components.hasBlockComponents(i))) continue;
                if (solid >= 0) return new InstallProbe(x, column, y, holder, solid, i, blocks);
                solid = i;
            }
        }
        throw new IllegalStateException("no pending generated terrain in the writable stash");
    }

    private static void writableRetry() throws Exception {
        String name = WORLD + "-writable";
        WorldConfig config = new WorldConfig();
        config.setCanSaveChunks(true);
        config.setSeed(12345L);
        config.setSpawningNPC(false);
        config.setIsSpawnMarkersEnabled(false);
        WorldConfig.class.getMethod("setSaveNewChunks", boolean.class).invoke(config, false);
        World world = Universe.get().makeWorld(name, Universe.get().validateWorldPath(name), config)
                .get(WAIT_SECONDS, TimeUnit.SECONDS);
        try {
            ChunkStore chunks = world.getChunkStore();
            for (var edit : Edit.values()) {
                if (edit == Edit.TERRAIN && !cc.irori.refixes.early.EarlyOptions.isMixinEnabled("MixinBlockSectionSaveMarks")) continue;
                writableCase(world, chunks, edit);
            }
        } finally {
            Universe.get().removeWorld(name);
        }
        System.out.println("[LocalVerify] Writable stash failure, retry and saved reload PASS");
    }

    private static void savingTurnedOn() throws Exception {
        String name = WORLD + "-saving-turned-on";
        WorldConfig config = new WorldConfig();
        config.setCanSaveChunks(false);
        config.setSeed(12345L);
        config.setSpawningNPC(false);
        config.setIsSpawnMarkersEnabled(false);
        World world = Universe.get().makeWorld(name, Universe.get().validateWorldPath(name), config)
                .get(WAIT_SECONDS, TimeUnit.SECONDS);
        try {
            ChunkStore chunks = world.getChunkStore();
            var column = chunks.getChunkReferenceAsync(ChunkUtil.indexChunk(X, Z), GetChunkFlags.NONE)
                    .get(WAIT_SECONDS, TimeUnit.SECONDS);
            setup(chunks.getLoader() instanceof RocksDbChunkStorageProvider.Loader, "expected cubic RocksDB storage");
            var loader = (RocksDbChunkStorageProvider.Loader) chunks.getLoader();
            InstallProbe probe = onThread(world, () -> findGeneratedSection(chunks, column, X));
            int y = probe.y;
            var ref = chunks.getChunkSectionReferenceAsync(X, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
            setup(loader.loadSectionHolder(X, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS) == null,
                    "section was saved while saving was off");
            onThread(world, () -> {
                require(probe.original.getComponent(PendingSpawnSection.getComponentType()) != null,
                        "loading with saving off consumed the pending spawn");
                world.getWorldConfig().setCanSaveChunks(true);
                var store = chunks.getStore();
                store.getComponent(ref, ChunkSection.getComponentType()).addKeepLoaded();
                probe.entityHolder(store.getComponent(ref, EntitySection.getComponentType()))
                        .ensureComponent(Dirty.getComponentType());
                setup(store.getComponent(ref, BlockSection.getComponentType())
                                .set(probe.solid, BlockType.EMPTY_ID, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER),
                        "could not edit generated terrain");
                probe.terrain[probe.solid] = BlockType.EMPTY_ID;
                store.getComponent(ref, ChunkSection.getComponentType()).markNeedsSaving();
                return null;
            });
            awaitSaved(world, chunks, ref);
            var saved = loader.loadSectionHolder(X, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
            require(saved != null, "the edit was not saved after saving was turned on");
            probe.assertTerrain(saved.getComponent(BlockSection.getComponentType()), "save after saving was turned on");

            onThread(world, () -> {
                chunks.getStore().getComponent(ref, ChunkSection.getComponentType()).removeKeepLoaded();
                chunks.removeSection(ref, RemoveReason.UNLOAD);
                return null;
            });
            var reloaded = chunks.getChunkSectionReferenceAsync(X, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
            boolean kept = onThread(world, () -> {
                var section = chunks.getStore().getComponent(reloaded, ChunkSection.getComponentType());
                section.addKeepLoaded();
                section.markNeedsSaving();
                return chunks.getStore().getComponent(reloaded, BlockSection.getComponentType()).get(probe.solid)
                        == BlockType.EMPTY_ID;
            });
            awaitSaved(world, chunks, reloaded);
            boolean stored = loader.loadSectionHolder(X, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS)
                    .getComponent(BlockSection.getComponentType()).get(probe.solid) == BlockType.EMPTY_ID;
            require(kept && stored, "generated terrain replaced an edit saved after saving was turned on: kept in memory "
                    + kept + ", kept on disk " + stored);
            probe.assertPayload(saved, Edit.TERRAIN, "save after saving was turned on");
        } finally {
            Universe.get().removeWorld(name);
        }
        System.out.println("[LocalVerify] Edit saved after saving was turned on PASS");
    }

    private static void awaitSaved(World world, ChunkStore chunks, Ref<ChunkStore> ref) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (onThread(world, () -> {
            var store = chunks.getStore();
            return busy(store.getComponent(ref, ChunkSection.getComponentType()))
                    || busy(store.getComponent(ref, EntitySection.getComponentType()))
                    || busy(store.getComponent(ref, BlockComponentSection.getComponentType()));
        })) {
            require(System.nanoTime() < deadline, "section save did not finish");
            Thread.sleep(50);
        }
    }

    private static boolean busy(Savable part) {
        return part.needsSaving() || part.isSaving();
    }

    private static void editLiveEntity(World world, Ref<ChunkStore> ref, EntitySection entities, Edit edit) throws Exception {
        var store = ref.getStore();
        var nonTicking = ChunkStore.REGISTRY.getNonTickingComponentType();
        store.tryRemoveComponent(ref, nonTicking);
        require(entities.getEntityHolders().isEmpty() && entities.getEntityReferences().size() == 1,
                "stashed entity did not materialize into the live store");
        var live = entities.getEntityReferences().iterator().next();
        var transform = live.getStore().getComponent(live, TransformComponent.getComponentType());
        var dirty = live.getStore().getComponent(live, Dirty.getComponentType());
        setup(transform != null && transform.getSectionRef() == ref && transform.getStorageState() == null
                        && dirty != null && !dirty.isDirty() && !dirty.isSaving(),
                "expected one clean, never-saved live entity in the stashed section");
        transform.getPosition().add(1, 0, 0);
        dirty.markDirty();
        require(dirty.isDirty() && dirty.pollCooldown(0) > 0 && !busy(entities),
                "expected only the live entity to be dirty and on cooldown");
        if (edit == Edit.LIVE_DIRTY) return;

        var data = new ChunkSavingSystems.Data();
        EntitySavingSystem.flushAllDirty(world, (IChunkSaver.Cubic) world.getChunkStore().getSaver(), data, null);
        data.waitForSavingChunks().get(WAIT_SECONDS, TimeUnit.SECONDS);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (dirty.isSaving()) {
            require(System.nanoTime() < deadline, "independent entity save did not settle");
            Thread.sleep(1);
        }
        require(!dirty.isDirty() && transform.getStorageState() != null && !busy(entities),
                "independent entity write did not finish with a clean entity section");
        store.ensureComponent(ref, nonTicking);
    }

    private static void writableCase(World world, ChunkStore chunks, Edit edit) throws Exception {
        try {
            int x = X + edit.ordinal();
            long index = ChunkUtil.indexChunk(x, Z);
            var column = chunks.getChunkReferenceAsync(index, GetChunkFlags.NONE).get(WAIT_SECONDS, TimeUnit.SECONDS);
            setup(column != null && column.isValid() && world.getWorldConfig().canSaveChunks(), "missing writable column");
            setup(chunks.getLoader() instanceof RocksDbChunkStorageProvider.Loader, "expected cubic RocksDB storage");
            setup(!(chunks.getGenerator() instanceof IWorldGen.Cubic), "the stock world generator is cubic");
            var loader = (RocksDbChunkStorageProvider.Loader) chunks.getLoader();
            InstallProbe probe = onThread(world, () -> findGeneratedSection(chunks, column, x));
            int y = probe.y;
            active = probe;
            try {
                chunks.getChunkSectionReferenceAsync(x, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
                throw new AssertionError("section installation did not hit the controlled failure");
            } catch (ExecutionException failure) {
                if (failure.getCause() != probe.failure) throw failure;
            }
            onThread(world, () -> {
                require(chunks.getChunkSectionReference(x, y, Z) == null, "failed section was published");
                var holders = chunks.getStore().getComponent(column, ChunkColumn.getComponentType()).getSectionHolders();
                require(holders != null && holders[y] == probe.original, "failed install lost the original holder");
                require(probe.original.getComponent(PendingSpawnSection.getComponentType()) != null,
                        "failed install consumed the original pending spawn");
                probe.assertPayload(probe.original, null, "failed install stash");
                var states = (Int3ObjectOpenHashMap<?>) SectionBackoffRegression.fieldValue(ChunkGrid.class, chunks, "chunkSections");
                SectionBackoffRegression.expireBackoff(states.get(x, y, Z));
                return null;
            });
            require(loader.loadSectionHolder(x, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS) == null,
                    "retry would have a saved section to fall back to");

            var retry = chunks.getChunkSectionReferenceAsync(x, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
            require(retry != null && probe.attempts == 2, "retry lost the generated section");
            onThread(world, () -> {
                probe.assertPayload(retry, null, "retry");
                require(probe.original.getComponent(PendingSpawnSection.getComponentType()) == null,
                        "successful install left the stash pending another spawn");
                var store = retry.getStore();
                require(!busy(store.getComponent(retry, ChunkSection.getComponentType()))
                                && !busy(store.getComponent(retry, EntitySection.getComponentType()))
                                && !busy(store.getComponent(retry, BlockComponentSection.getComponentType())),
                        "install forced a save despite SaveNewChunks=false");
                chunks.removeSection(retry, RemoveReason.UNLOAD);
                return null;
            });
            require(loader.loadSectionHolder(x, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS) == null,
                    "clean unload unexpectedly persisted the generated section");
            var ref = chunks.getChunkSectionReferenceAsync(x, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
            require(ref != null && probe.attempts == 3, "clean stash reload failed");
            onThread(world, () -> {
                probe.assertPayload(ref, null, "clean reload");
                var store = chunks.getStore();
                var owner = store.getComponent(ref, ChunkSection.getComponentType());
                var entities = store.getComponent(ref, EntitySection.getComponentType());
                var components = store.getComponent(ref, BlockComponentSection.getComponentType());
                owner.addKeepLoaded();
                setup(!busy(owner) && !busy(entities) && !busy(components), "section was not clean before " + edit);
                switch (edit) {
                    case TERRAIN -> {
                        probe.entityHolder(entities).ensureComponent(Dirty.getComponentType());
                        var blocks = store.getComponent(ref, BlockSection.getComponentType());
                        setup(blocks.set(probe.solid, BlockType.EMPTY_ID, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER),
                                "could not edit generated terrain");
                        probe.terrain[probe.solid] = BlockType.EMPTY_ID;
                    }
                    case ENTITY -> {
                        var entity = probe.entityHolder(entities);
                        entity.getComponent(TransformComponent.getComponentType()).getPosition().add(1, 0, 0);
                        entity.ensureAndGetComponent(Dirty.getComponentType()).markDirty();
                        entities.markNeedsSaving();
                    }
                    case LIVE_SAVED, LIVE_DIRTY -> editLiveEntity(world, ref, entities, edit);
                    case CONTAINER -> {
                        probe.entityHolder(entities).ensureComponent(Dirty.getComponentType());
                        probe.chest(components).setStayOpenWhenEmpty(true);
                        components.markBlockNeedsSaving(probe.container);
                    }
                }
                boolean liveEdit = edit == Edit.LIVE_SAVED || edit == Edit.LIVE_DIRTY;
                if (liveEdit) {
                    require(!busy(owner) && !busy(entities) && !busy(components),
                            "a section mark would mask the entity-only scan after " + edit);
                    if (edit == Edit.LIVE_SAVED) {
                        var parked = probe.entityHolder(entities);
                        var dirty = parked.getComponent(Dirty.getComponentType());
                        require(dirty != null && !dirty.isDirty() && !dirty.isSaving()
                                        && parked.getComponent(TransformComponent.getComponentType()).getStorageState() != null,
                                "parking did not preserve the independently saved state");
                    }
                } else {
                    require(owner.needsSaving() == (edit == Edit.TERRAIN) && entities.needsSaving() == (edit == Edit.ENTITY)
                                    && components.needsSaving() == (edit == Edit.CONTAINER),
                            "expected only " + edit + " to be dirty before the scan");
                }
                if (edit == Edit.CONTAINER || liveEdit) {
                    var data = new ChunkSavingSystems.Data();
                    SectionSavingSystem.flushAllDirty(store, (IChunkSaver.Cubic) chunks.getSaver(), data, null);
                    data.waitForSavingChunks().get(WAIT_SECONDS, TimeUnit.SECONDS);
                    require(!owner.needsSaving() && !entities.needsSaving() && !components.needsSaving(),
                            "one-pass shutdown left a sibling for a later tick");
                    var saved = loader.loadSectionHolder(x, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
                    require(saved != null, "single section flush omitted terrain after " + edit);
                    probe.assertPayload(saved, edit, "single section flush after " + edit);
                    if (edit == Edit.LIVE_DIRTY) store.ensureComponent(ref, ChunkStore.REGISTRY.getNonTickingComponentType());
                }
                return null;
            });
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            while (onThread(world, () -> {
                var store = chunks.getStore();
                return busy(store.getComponent(ref, ChunkSection.getComponentType()))
                        || busy(store.getComponent(ref, EntitySection.getComponentType()))
                        || busy(store.getComponent(ref, BlockComponentSection.getComponentType()));
            })) {
                require(System.nanoTime() < deadline, "section save did not finish after " + edit);
                Thread.sleep(50);
            }
            var saved = loader.loadSectionHolder(x, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
            require(saved != null, "missing RocksDB terrain after " + edit);
            probe.assertPayload(saved, edit, "RocksDB after " + edit);
            onThread(world, () -> {
                chunks.getStore().getComponent(ref, ChunkSection.getComponentType()).removeKeepLoaded();
                var holders = chunks.getStore().getComponent(column, ChunkColumn.getComponentType()).getSectionHolders();
                require(holders == null || holders[y] == null, "saved section retained a stale stash");
                chunks.removeSection(ref, RemoveReason.UNLOAD);
                require(chunks.getChunkSectionReference(x, y, Z) == null && chunks.getChunkReference(index) == column,
                        "section did not unload independently of its retained column");
                return null;
            });
            var reloaded = chunks.getChunkSectionReferenceAsync(x, y, Z).get(WAIT_SECONDS, TimeUnit.SECONDS);
            require(reloaded != null && probe.attempts == 4, "missing independent section reload from storage");
            onThread(world, () -> {
                probe.assertPayload(reloaded, edit, "retained column reload after " + edit);
                return null;
            });
        } finally {
            active = null;
        }
    }

    private static int[] blocks(World world, ChunkStore chunks, Ref<ChunkStore> section) throws Exception {
        if (section == null) return new int[ChunkUtil.SIZE_BLOCKS];
        return onThread(world, () -> copyBlocks(chunks.getStore().getComponent(section, BlockSection.getComponentType())));
    }

    private static int[] copyBlocks(BlockSection blocks) {
        int[] copy = new int[ChunkUtil.SIZE_BLOCKS];
        if (blocks != null) for (int i = 0; i < copy.length; i++) copy[i] = blocks.get(i);
        return copy;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void setup(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static <T> T onThread(World world, Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        world.execute(task);
        return task.get(30, TimeUnit.SECONDS);
    }
}
