package cc.irori.refixes.listener;

import cc.irori.refixes.config.impl.UnknownBlockCleanerConfig;
import cc.irori.refixes.early.accessor.BlockComponentSectionAccess;
import cc.irori.refixes.early.duck.UnknownFluidScannable;
import cc.irori.refixes.early.util.RefixesScheduler;
import cc.irori.refixes.jfr.RefixesEvents;
import cc.irori.refixes.util.Early;
import cc.irori.refixes.util.Logs;
import com.hypixel.hytale.assetstore.map.BlockTypeAssetMap;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.event.events.player.AddPlayerToWorldEvent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.HeightmapColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import it.unimi.dsi.fastutil.shorts.Short2ReferenceMaps;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

public final class UnknownBlockCleaner {
    private static final HytaleLogger LOGGER = Logs.logger();
    private static final LongAdder REMOVED = RefixesEvents.counter("UnknownBlockCleaner removed");
    private static final Map<World, WorldQueue> pendingSections = new IdentityHashMap<>();
    private static ScheduledFuture<?> cleanerTask;
    private static volatile long generation;
    private static volatile boolean running;

    private UnknownBlockCleaner() {}

    public static synchronized void registerEvents(JavaPlugin plugin) {
        shutdown();
        try {
            start(plugin, generation);
        } catch (RuntimeException e) {
            shutdown();
            throw e;
        }
    }

    private static void start(JavaPlugin plugin, long currentGeneration) {
        running = true;
        plugin.getChunkStoreRegistry().registerSystem(new SectionAddedSystem(currentGeneration));
        plugin.getEventRegistry().registerGlobal(AddPlayerToWorldEvent.class, event -> {
            if (isRunning(currentGeneration)) {
                cleanPlayerInventory(event);
            }
        });
        int intervalMs = Math.max(20, UnknownBlockCleanerConfig.get().getValue(UnknownBlockCleanerConfig.INTERVAL_MS));
        cleanerTask = RefixesScheduler.get()
                .scheduleAtFixedRate(
                        () -> {
                            try {
                                drainQueue(currentGeneration);
                            } catch (Exception e) {
                                LOGGER.atSevere().withCause(e).log("Error in unknown block cleaner");
                            }
                        },
                        1000,
                        intervalMs,
                        TimeUnit.MILLISECONDS);
    }

    public static synchronized void shutdown() {
        running = false;
        generation++;
        if (cleanerTask != null) {
            cleanerTask.cancel(false);
            cleanerTask = null;
        }
        pendingSections.clear();
    }

    private static boolean isRunning(long currentGeneration) {
        return running && generation == currentGeneration;
    }

    private static synchronized void enqueue(World world, Ref<ChunkStore> ref, long currentGeneration) {
        if (isRunning(currentGeneration)) {
            pendingSections.computeIfAbsent(world, WorldQueue::new).sections.addLast(ref);
        }
    }

    private static boolean ownsWorld(World world) {
        return world.isAlive() && Universe.get().getWorld(world.getName()) == world;
    }

    private static synchronized void drainQueue(long currentGeneration) {
        if (!isRunning(currentGeneration) || pendingSections.isEmpty()) return;

        var worlds = pendingSections.keySet().iterator();
        while (worlds.hasNext()) {
            World world = worlds.next();
            if (!ownsWorld(world)) {
                worlds.remove();
                continue;
            }
            WorldQueue queue = pendingSections.get(world);
            if (queue.scheduled) continue;
            queue.scheduled = true;
            try {
                world.execute(queue.drain);
            } catch (RuntimeException e) {
                queue.scheduled = false;
                LOGGER.atWarning().atMostEvery(1, TimeUnit.MINUTES).withCause(e).log(
                        "Unable to schedule unknown section cleanup in world '%s'", world.getName());
            }
        }
    }

    private static void processSections(World world, long currentGeneration) {
        WorldQueue queue;
        synchronized (UnknownBlockCleaner.class) {
            if (!isRunning(currentGeneration)) return;
            queue = pendingSections.get(world);
            if (queue == null) return;
        }
        try {
            if (!ownsWorld(world)) return;
            int budgetMs = Math.max(1, UnknownBlockCleanerConfig.get().getValue(UnknownBlockCleanerConfig.BUDGET_MS));
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(budgetMs);
            do {
                Ref<ChunkStore> ref;
                synchronized (UnknownBlockCleaner.class) {
                    if (!isRunning(currentGeneration) || !world.isAlive()) return;
                    ref = queue.sections.pollFirst();
                }
                if (ref == null) return;
                try {
                    cleanSection(ref);
                } catch (Exception e) {
                    LOGGER.atWarning().withCause(e).log("Error cleaning section in world '%s'", world.getName());
                }
            } while (System.nanoTime() - deadline < 0);
        } finally {
            synchronized (UnknownBlockCleaner.class) {
                queue.scheduled = false;
                if (queue.sections.isEmpty() || !ownsWorld(world)) pendingSections.remove(world, queue);
            }
        }
    }

    private static void cleanSection(Ref<ChunkStore> sectionRef) {
        if (!sectionRef.isValid()) {
            return;
        }
        Store<ChunkStore> store = sectionRef.getStore();
        ChunkSection section = store.getComponent(sectionRef, ChunkSection.getComponentType());
        if (section == null) {
            return;
        }
        World world = store.getExternalData().getWorld();
        Map<String, Integer> removedCounts = new HashMap<>();
        String[] exclude = UnknownBlockCleanerConfig.get().getValue(UnknownBlockCleanerConfig.EXCLUDE);
        BlockComponentSection blockComponents =
                store.getComponent(sectionRef, BlockComponentSection.getComponentType());
        cleanBlocks(sectionRef, section, blockComponents, removedCounts, exclude);
        cleanFluids(store, sectionRef, section, removedCounts, exclude);
        cleanContainers(store, section, blockComponents, removedCounts, exclude);
        if (!removedCounts.isEmpty()) {
            section.markNeedsSaving();
            Ref<ChunkStore> columnRef = section.getChunkColumnReference();
            if (columnRef != null && columnRef.isValid()) {
                WorldChunk chunk = store.getComponent(columnRef, WorldChunk.getComponentType());
                if (chunk != null) {
                    chunk.markNeedsSaving();
                }
            }
            int total =
                    removedCounts.values().stream().mapToInt(Integer::intValue).sum();
            LOGGER.atInfo().log(
                    "Cleaned %d unknown entries (%d types) from section (%d, %d, %d) in world '%s': %s",
                    total,
                    removedCounts.size(),
                    section.getX(),
                    section.getY(),
                    section.getZ(),
                    world.getName(),
                    removedCounts);
            REMOVED.add(total);
        }
    }

    private static void cleanBlocks(
            Ref<ChunkStore> sectionRef,
            ChunkSection section,
            BlockComponentSection blockComponents,
            Map<String, Integer> removedCounts,
            String[] exclude) {
        Store<ChunkStore> store = sectionRef.getStore();
        BlockSection blocks = store.getComponent(sectionRef, BlockSection.getComponentType());
        if (blocks == null || blocks.isSolidAir() || !sectionHasUnknown(blocks)) {
            return;
        }
        Ref<ChunkStore> columnRef = section.getChunkColumnReference();
        if (columnRef == null || !columnRef.isValid()) {
            return;
        }
        HeightmapColumn heightmap = store.getComponent(columnRef, HeightmapColumn.getComponentType());
        if (heightmap == null) {
            return;
        }
        ChunkStore chunkStore = store.getExternalData();
        BlockTypeAssetMap<String, BlockType> assetMap = BlockType.getAssetMap();
        int startX = section.getX() << ChunkUtil.BITS;
        int startY = section.getY() << ChunkUtil.BITS;
        int startZ = section.getZ() << ChunkUtil.BITS;
        for (int x = 0; x < ChunkUtil.SIZE; x++) {
            for (int z = 0; z < ChunkUtil.SIZE; z++) {
                for (int y = 0; y < ChunkUtil.SIZE; y++) {
                    try {
                        BlockType blockType = assetMap.getAsset(blocks.get(x, y, z));
                        if (blockType != null
                                && blockType.isUnknown()
                                && !isExcluded(blockType.getId(), exclude)
                                && BlockOperations.setBlock(
                                        chunkStore,
                                        sectionRef,
                                        section,
                                        blocks,
                                        blockComponents,
                                        heightmap,
                                        startX + x,
                                        startY + y,
                                        startZ + z,
                                        BlockType.EMPTY_ID,
                                        BlockType.EMPTY,
                                        RotationTuple.NONE_INDEX,
                                        FillerBlockUtil.NO_FILLER,
                                        SetBlockSettings.NONE)) {
                            section.markNeedsSaving();
                            removedCounts.merge(blockType.getId(), 1, Integer::sum);
                        }
                    } catch (Throwable e) {
                        LOGGER.atWarning().withCause(e).log(
                                "Error cleaning block at (%d, %d, %d) in world '%s'",
                                startX + x,
                                startY + y,
                                startZ + z,
                                chunkStore.getWorld().getName());
                    }
                }
            }
        }
    }

    private static void cleanFluids(
            Store<ChunkStore> store,
            Ref<ChunkStore> sectionRef,
            ChunkSection section,
            Map<String, Integer> removedCounts,
            String[] exclude) {
        if (!UnknownBlockCleanerConfig.get().getValue(UnknownBlockCleanerConfig.SCAN_FLUIDS)) {
            return;
        }
        FluidSection fluids = store.getComponent(sectionRef, FluidSection.getComponentType());
        if (fluids == null
                || fluids.isEmpty()
                || (Early.isEnabled()
                        && fluids instanceof UnknownFluidScannable scannable
                        && !scannable.refixes$hasUnknownFluid())) {
            return;
        }
        for (int x = 0; x < ChunkUtil.SIZE; x++) {
            for (int z = 0; z < ChunkUtil.SIZE; z++) {
                for (int y = 0; y < ChunkUtil.SIZE; y++) {
                    try {
                        Fluid fluid = fluids.getFluid(x, y, z);
                        if (fluid != null
                                && fluid.isUnknown()
                                && !isExcluded(fluid.getId(), exclude)
                                && fluids.setFluid(x, y, z, Fluid.EMPTY, (byte) 0)) {
                            section.markNeedsSaving();
                            removedCounts.merge("fluid/" + fluid.getId(), 1, Integer::sum);
                        }
                    } catch (Throwable e) {
                        LOGGER.atWarning().withCause(e).log(
                                "Error cleaning fluid at section-local (%d, %d, %d) in world '%s'",
                                x, y, z, store.getExternalData().getWorld().getName());
                    }
                }
            }
        }
    }

    private static void cleanContainers(
            Store<ChunkStore> store,
            ChunkSection section,
            BlockComponentSection blockComponents,
            Map<String, Integer> removedCounts,
            String[] exclude) {
        if (!UnknownBlockCleanerConfig.get().getValue(UnknownBlockCleanerConfig.SCAN_CONTAINERS)
                || blockComponents == null) {
            return;
        }
        String worldName = store.getExternalData().getWorld().getName();
        if (Early.isEnabled() && blockComponents instanceof BlockComponentSectionAccess access) {
            var references = Short2ReferenceMaps.fastIterator(access.refixes$getBlockReferences());
            while (references.hasNext()) {
                var entry = references.next();
                cleanBlockContainer(
                        store, section, blockComponents, entry.getShortKey(), entry.getValue(), removedCounts, exclude);
            }
        } else {
            for (int index = 0; index < ChunkUtil.SIZE * ChunkUtil.SIZE * ChunkUtil.SIZE; index++) {
                cleanBlockContainer(
                        store,
                        section,
                        blockComponents,
                        index,
                        blockComponents.getBlockReference(index),
                        removedCounts,
                        exclude);
            }
        }
        for (var entry : blockComponents.getBlockHolders().short2ObjectEntrySet()) {
            ItemContainerBlock containerBlock = entry.getValue().getComponent(ItemContainerBlock.getComponentType());
            if (containerBlock != null
                    && cleanItemContainer(containerBlock.getItemContainer(), removedCounts, worldName, exclude)) {
                blockComponents.markBlockNeedsSaving(entry.getShortKey());
                section.markNeedsSaving();
            }
        }
    }

    private static void cleanBlockContainer(
            Store<ChunkStore> store,
            ChunkSection section,
            BlockComponentSection blockComponents,
            int index,
            Ref<ChunkStore> blockRef,
            Map<String, Integer> removedCounts,
            String[] exclude) {
        if (blockRef == null || !blockRef.isValid() || blockRef.getStore() != store) return;
        ItemContainerBlock containerBlock = store.getComponent(blockRef, ItemContainerBlock.getComponentType());
        if (containerBlock != null
                && cleanItemContainer(
                        containerBlock.getItemContainer(),
                        removedCounts,
                        store.getExternalData().getWorld().getName(),
                        exclude)) {
            blockComponents.markBlockNeedsSaving(index);
            section.markNeedsSaving();
        }
    }

    private static void cleanPlayerInventory(AddPlayerToWorldEvent event) {
        if (!UnknownBlockCleanerConfig.get().getValue(UnknownBlockCleanerConfig.SCAN_PLAYER_INVENTORIES)) {
            return;
        }
        World world = event.getWorld();
        Holder<EntityStore> holder = event.getHolder();
        if (world == null || holder == null) {
            return;
        }
        Map<String, Integer> removedCounts = new HashMap<>();
        String[] exclude = UnknownBlockCleanerConfig.get().getValue(UnknownBlockCleanerConfig.EXCLUDE);
        for (ComponentType<EntityStore, ? extends InventoryComponent> type : InventoryComponent.EVERYTHING) {
            InventoryComponent inventory = holder.getComponent(type);
            if (inventory != null) {
                cleanItemContainer(inventory.getInventory(), removedCounts, world.getName(), exclude);
            }
        }
        if (!removedCounts.isEmpty()) {
            int total =
                    removedCounts.values().stream().mapToInt(Integer::intValue).sum();
            LOGGER.atInfo().log(
                    "Cleaned %d unknown items (%d types) from a player's inventory in world '%s': %s",
                    total, removedCounts.size(), world.getName(), removedCounts);
            REMOVED.add(total);
        }
    }

    private static boolean cleanItemContainer(
            ItemContainer container, Map<String, Integer> removedCounts, String worldName, String[] exclude) {
        if (container == null) {
            return false;
        }
        boolean changed = false;
        short capacity = container.getCapacity();
        for (short slot = 0; slot < capacity; slot++) {
            try {
                ItemStack stack = container.getItemStack(slot);
                if (stack != null
                        && !stack.isEmpty()
                        && stack.getItem() == Item.UNKNOWN
                        && !isExcluded(stack.getItemId(), exclude)
                        && container.setItemStackForSlot(slot, ItemStack.EMPTY).succeeded()) {
                    changed = true;
                    removedCounts.merge("item/" + stack.getItemId(), Math.max(1, stack.getQuantity()), Integer::sum);
                }
            } catch (Throwable t) {
                LOGGER.atWarning().withCause(t).log("Error cleaning item slot %d in world '%s'", slot, worldName);
            }
        }
        return changed;
    }

    private static boolean isExcluded(String id, String[] exclude) {
        if (id == null || exclude == null || exclude.length == 0) {
            return false;
        }
        for (String prefix : exclude) {
            if (prefix != null && !prefix.isEmpty() && id.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sectionHasUnknown(BlockSection section) {
        BlockTypeAssetMap<String, BlockType> assetMap = BlockType.getAssetMap();
        for (int blockId : section.values()) {
            if (blockId == 0) {
                continue;
            }
            BlockType blockType = assetMap.getAsset(blockId);
            if (blockType != null && blockType.isUnknown()) {
                return true;
            }
        }
        return false;
    }

    private static final class WorldQueue {
        final ArrayDeque<Ref<ChunkStore>> sections = new ArrayDeque<>();
        final Runnable drain;
        boolean scheduled;

        WorldQueue(World world) {
            long currentGeneration = generation;
            drain = () -> processSections(world, currentGeneration);
        }
    }

    public static final class SectionAddedSystem extends RefSystem<ChunkStore> {
        private final long currentGeneration;

        private SectionAddedSystem(long currentGeneration) {
            this.currentGeneration = currentGeneration;
        }

        @Override
        public void onEntityAdded(
                Ref<ChunkStore> ref,
                AddReason reason,
                Store<ChunkStore> store,
                CommandBuffer<ChunkStore> commandBuffer) {
            enqueue(store.getExternalData().getWorld(), ref, currentGeneration);
        }

        @Override
        public void onEntityRemove(
                Ref<ChunkStore> ref,
                RemoveReason reason,
                Store<ChunkStore> store,
                CommandBuffer<ChunkStore> commandBuffer) {}

        @Override
        public Query<ChunkStore> getQuery() {
            return ChunkSection.getComponentType();
        }
    }
}
