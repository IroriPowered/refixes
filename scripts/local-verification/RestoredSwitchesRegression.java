package local.hyinit.verify;

import com.google.gson.JsonObject;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.console.ConsoleSender;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.modules.entity.repulsion.Repulsion;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.spawning.SpawnTestResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Positive boot checks for the opt-in UnknownBlockCleaner, RepulsionTicker and RepulsionNeighbors. The seed boot
 * places a block, a fluid and a container item of the test asset pack in a saved world. The pack is then removed and
 * the world reloaded with the cleaner off (everything stays) and on (everything is removed, a stock block stays).
 * The same boots spawn NPCs in a loaded flat world, add repulsion with {@code /repulsion add entity} and read the
 * repulsion patch counters.
 */
public final class RestoredSwitchesRegression {
    static final String WORLD = "refixes-restored";
    static final String BLOCK = "Refixes_Test_Block";
    static final String FLUID = "Refixes_Test_Fluid";
    static final String ITEM = "Refixes_Test_Item";
    static final String CHEST = "Furniture_Crude_Chest_Small";
    static final String STONE = "Rock_Stone";
    static final int Y = 100;
    static final int BLOCK_X = 1, FLUID_X = 6, CHEST_X = 10, STONE_X = 13, Z = 6;
    static final int[][] FLUID_WALLS = {{-1, 0, 0}, {1, 0, 0}, {0, 0, -1}, {0, 0, 1}, {0, -1, 0}};
    static final String REPULSION_WORLD = "refixes-repulsion";
    static final String NPC_ROLE = "Sheep";
    static final int NPCS = 6;
    /** Top of the default flat world's single grass layer. */
    static final double GROUND = 1;

    private RestoredSwitchesRegression() {}

    public static void observeBoot(HytaleServer server) {
        Thread thread = new Thread(() -> run(server), "refixes-restored-check");
        thread.setDaemon(true);
        thread.start();
    }

    private static void run(HytaleServer server) {
        JsonObject result = new JsonObject();
        try {
            Universe.get().getUniverseReady().get(180, TimeUnit.SECONDS);
            String mode = Files.readString(Path.of("restored-mode.txt")).trim();
            result.addProperty("mode", mode);
            result.add("mixins", mixins());
            outcome(result, "cleaner", () -> mode.equals("seed") ? seed() : cleaner(mode.equals("on")));
            if (!mode.equals("seed")) outcome(result, "repulsion", () -> repulsion(mode.equals("on")));
        } catch (Throwable failure) {
            failure.printStackTrace();
            result.addProperty("error", failure.toString());
        }
        try {
            Files.writeString(Path.of("restored-result.json"), result.toString());
            JsonObject boot = new JsonObject();
            boot.addProperty("status", "booted");
            Files.writeString(Path.of("boot-result.json"), boot.toString());
            System.out.println("[LocalVerify] Restored switches: " + result);
        } catch (Throwable failure) {
            failure.printStackTrace();
            server.shutdownServer(ShutdownReason.CRASH);
        }
    }

    private interface Check {
        String run() throws Exception;
    }

    private static void outcome(JsonObject result, String name, Check check) {
        String outcome;
        try {
            outcome = check.run();
        } catch (AssertionError failure) {
            failure.printStackTrace();
            outcome = "fail: " + failure.getMessage();
        } catch (Throwable failure) {
            failure.printStackTrace();
            outcome = "error: " + failure;
        }
        result.addProperty(name, outcome);
    }

    private static JsonObject mixins() throws Exception {
        Class<?> options = Class.forName("cc.irori.refixes.early.EarlyOptions");
        JsonObject out = new JsonObject();
        for (String mixin : List.of(
                "MixinRepulsionTicker", "MixinRepulsionNeighbors", "MixinFluidSection", "MixinBlockComponentSectionAccess"))
            out.addProperty(mixin, (boolean) options.getMethod("isMixinEnabled", String.class).invoke(null, mixin));
        return out;
    }

    private static String seed() throws Exception {
        World world = Universe.get().addWorld(WORLD, "Void", null).get(60, TimeUnit.SECONDS);
        ChunkStore chunks = world.getChunkStore();
        Ref<ChunkStore> section = section(chunks);
        int block = BlockType.getAssetMap().getIndex(BLOCK);
        int chest = BlockType.getAssetMap().getIndex(CHEST);
        int stone = BlockType.getAssetMap().getIndex(STONE);
        int fluid = Fluid.getAssetMap().getIndex(FLUID);
        require(block >= 0 && chest >= 0 && stone >= 0 && fluid >= 0,
                "the test pack or stock assets are missing: block " + block + ", chest " + chest + ", stone " + stone
                        + ", fluid " + fluid);
        require(!BlockType.getAssetMap().getAsset(block).isUnknown(), "the test block loaded as unknown");
        return onWorld(world, () -> {
            Store<ChunkStore> store = chunks.getStore();
            List<int[]> places = new ArrayList<>(List.of(
                    new int[] {BLOCK_X, Y, Z, block}, new int[] {CHEST_X, Y, Z, chest}, new int[] {STONE_X, Y, Z, stone}));
            // Stone around the fluid keeps it from flowing while the seed world ticks.
            for (int[] wall : FLUID_WALLS) places.add(new int[] {FLUID_X + wall[0], Y + wall[1], Z + wall[2], stone});
            for (int[] place : places) {
                BlockOperations.setBlock(chunks, section, place[0], place[1], place[2], place[3],
                        BlockType.getAssetMap().getAsset(place[3]), RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER,
                        SetBlockSettings.NONE);
            }
            store.getComponent(section, FluidSection.getComponentType())
                    .setFluid(FLUID_X, Y, Z, fluid, (byte) Fluid.getAssetMap().getAsset(fluid).getMaxFluidLevel());
            ItemContainerBlock container = container(store, section);
            require(container != null, "the placed chest has no item container");
            require(container.getItemContainer().setItemStackForSlot((short) 0, new ItemStack(ITEM, 3)).succeeded(),
                    "could not put the test item in the chest");
            BlockComponentSection components = store.getComponent(section, BlockComponentSection.getComponentType());
            components.markBlockNeedsSaving(ChunkUtil.indexBlock(CHEST_X, Y, Z));
            store.getComponent(section, ChunkSection.getComponentType()).markNeedsSaving();
            return "seeded";
        });
    }

    private static String cleaner(boolean enabled) throws Exception {
        World world = Universe.get().getWorld(WORLD);
        require(world != null, "the seeded world did not load");
        ChunkStore chunks = world.getChunkStore();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(enabled ? 20 : 5);
        String state;
        do {
            Thread.sleep(250);
            // The section can unload and reload between polls, so every check looks its ref up again.
            Ref<ChunkStore> section = section(chunks);
            state = onWorld(world, () -> section.isValid() ? state(chunks.getStore(), section) : "section reloading");
        } while (System.nanoTime() < deadline && !(enabled && state.equals("removed")));
        String expected = enabled ? "removed" : "kept";
        require(state.equals(expected), "expected " + expected + " with the cleaner " + (enabled ? "on" : "off")
                + ", the section has " + state);
        return state;
    }

    private static String state(Store<ChunkStore> store, Ref<ChunkStore> section) {
        BlockSection blocks = store.getComponent(section, BlockSection.getComponentType());
        BlockType block = BlockType.getAssetMap().getAsset(blocks.get(BLOCK_X, Y, Z));
        BlockType stone = BlockType.getAssetMap().getAsset(blocks.get(STONE_X, Y, Z));
        Fluid fluid = store.getComponent(section, FluidSection.getComponentType()).getFluid(FLUID_X, Y, Z);
        ItemContainerBlock container = container(store, section);
        ItemStack item = container == null ? null : container.getItemContainer().getItemStack((short) 0);
        String blockState = block == null ? "missing" : block.isUnknown() && BLOCK.equals(block.getId()) ? "unknown"
                : block.getId();
        String fluidState = fluid == null ? "missing" : fluid.isUnknown() && FLUID.equals(fluid.getId()) ? "unknown"
                : fluid.getId();
        String itemState = container == null ? "no chest" : ItemStack.isEmpty(item) ? "empty"
                : ITEM.equals(item.getItemId()) ? "unknown" : item.getItemId();
        if (stone == null || !STONE.equals(stone.getId())) return "a changed stock block " + stone;
        if (blockState.equals("unknown") && fluidState.equals("unknown") && itemState.equals("unknown")) return "kept";
        if (block.getId().equals(BlockType.EMPTY.getId()) && fluid.getId().equals(Fluid.EMPTY.getId())
                && itemState.equals("empty")) return "removed";
        return "block " + blockState + ", fluid " + fluidState + ", chest item " + itemState;
    }

    private static String repulsion(boolean enabled) throws Exception {
        World world = repulsionWorld();
        ChunkStore chunks = world.getChunkStore();
        // As the bench horde driver does: load the columns and the ground sections ticking before spawning, so the
        // NPCs stay in the entity store instead of being parked in a non-ticking section.
        List<CompletableFuture<?>> loads = new ArrayList<>();
        for (int cx = -1; cx <= 1; cx++)
            for (int cz = -1; cz <= 1; cz++) {
                loads.add(chunks.getChunkReferenceAsync(ChunkUtil.indexChunk(cx, cz), GetChunkFlags.SET_TICKING));
                loads.add(chunks.getChunkSectionReferenceAsync(cx, 0, cz, GetChunkFlags.SET_TICKING));
            }
        CompletableFuture.allOf(loads.toArray(new CompletableFuture[0])).get(120, TimeUnit.SECONDS);
        Store<EntityStore> store = world.getEntityStore().getStore();
        List<Ref<EntityStore>> npcs = new ArrayList<>();
        onWorld(world, () -> {
            for (int i = 0; i < NPCS; i++) {
                SpawnTestResult spawned = NPCPlugin.get().spawnNPCWithColumnProbe(store, NPC_ROLE, null, world,
                        4 + i, 8, GROUND, Rotation3f.ZERO, (npc, ref, s) -> npcs.add(ref));
                require(spawned == SpawnTestResult.TEST_OK, "could not spawn " + NPC_ROLE + ": " + spawned);
            }
            return null;
        });
        require(npcs.size() == NPCS, "spawned " + npcs.size() + " of " + NPCS + " NPCs");
        List<String> uuids = onWorld(world, () -> {
            List<String> out = new ArrayList<>();
            for (Ref<EntityStore> npc : npcs) {
                require(npc.isValid(), "a spawned NPC left the entity store");
                out.add(store.getComponent(npc, UUIDComponent.getComponentType()).getUuid().toString());
            }
            return out;
        });
        for (String uuid : uuids) {
            CommandManager.get().handleCommand(ConsoleSender.INSTANCE,
                    "repulsion add entity DefaultRepulsion " + uuid + " --world " + world.getName())
                    .get(30, TimeUnit.SECONDS);
        }
        int repelled = onWorld(world, () -> {
            int count = 0;
            for (Ref<EntityStore> npc : npcs)
                if (npc.isValid() && store.getArchetype(npc).contains(Repulsion.getComponentType())) count++;
            return count;
        });
        require(repelled == NPCS, "/repulsion add reached " + repelled + " of " + NPCS + " NPCs");
        long until = world.getTick() + 60;
        while (world.getTick() < until) Thread.sleep(20);
        Map<String, long[]> counters = counters();
        StringBuilder seen = new StringBuilder();
        boolean anyMoved = false, allMoved = true;
        for (String key : List.of("RepulsionTicker", "RepulsionNeighbors")) {
            long reached = counters.get(key)[0];
            long effect = counters.get(key)[1];
            seen.append(key).append(" reached ").append(reached).append(" effect ").append(effect).append("; ");
            anyMoved |= reached > 0 || effect > 0;
            allMoved &= reached > 0 && effect > 0;
        }
        require(enabled ? allMoved : !anyMoved, (enabled ? "counters did not move with the switches on: "
                : "counters moved with the switches off: ") + seen);
        return "pass: " + seen.toString().trim();
    }

    /** A flat world that never unloads, so the spawned NPCs keep ticking. Deleted again on the next boot. */
    private static World repulsionWorld() throws Exception {
        WorldConfig config = new WorldConfig();
        config.setWorldGenProvider(new FlatWorldGenProvider());
        config.setCanUnloadChunks(false);
        config.setCanSaveChunks(false);
        config.setSpawningNPC(false);
        config.setIsSpawnMarkersEnabled(false);
        config.setDeleteOnUniverseStart(true);
        return Universe.get()
                .makeWorld(REPULSION_WORLD, Universe.get().validateWorldPath(REPULSION_WORLD), config)
                .get(120, TimeUnit.SECONDS);
    }

    private static Map<String, long[]> counters() throws Exception {
        Class<?> counters = Class.forName("cc.irori.refixes.early.util.PatchCounters");
        require(counters.getField("ENABLED").getBoolean(null), "Mixins.Diagnostics.PatchCounters is off");
        Map<String, long[]> out = new java.util.HashMap<>();
        for (Object snapshot : (List<?>) counters.getMethod("snapshot").invoke(null)) {
            Class<?> type = snapshot.getClass();
            out.put((String) type.getMethod("key").invoke(snapshot), new long[] {
                (long) type.getMethod("reached").invoke(snapshot), (long) type.getMethod("effect").invoke(snapshot)});
        }
        return out;
    }

    private static Ref<ChunkStore> section(ChunkStore chunks) throws Exception {
        chunks.getChunkReferenceAsync(ChunkUtil.indexChunk(0, 0), GetChunkFlags.SET_TICKING).get(120, TimeUnit.SECONDS);
        Ref<ChunkStore> section = chunks.getChunkSectionReferenceAtBlockAsync(BLOCK_X, Y, Z, GetChunkFlags.SET_TICKING)
                .get(120, TimeUnit.SECONDS);
        require(section != null, "no section at y " + Y);
        return section;
    }

    private static ItemContainerBlock container(Store<ChunkStore> store, Ref<ChunkStore> section) {
        BlockComponentSection components = store.getComponent(section, BlockComponentSection.getComponentType());
        Ref<ChunkStore> chest = components == null ? null : components.getBlockReference(ChunkUtil.indexBlock(CHEST_X, Y, Z));
        return chest == null || !chest.isValid() ? null : store.getComponent(chest, ItemContainerBlock.getComponentType());
    }

    private static <T> T onWorld(World world, Callable<T> task) throws Exception {
        FutureTask<T> run = new FutureTask<>(task);
        world.execute(run);
        return run.get(30, TimeUnit.SECONDS);
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
