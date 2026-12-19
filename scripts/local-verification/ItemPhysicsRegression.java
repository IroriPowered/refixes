package local.hyinit.verify;

import static local.hyinit.verify.BackportRegression.require;
import static local.hyinit.verify.BackportRegression.setup;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.modules.physics.component.PhysicsValues;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.joml.Vector3d;

final class ItemPhysicsRegression {

    static final String ITEM_WORLD = "refixes-item-reload";

    static final double ITEM_Y = 120;

    static final int ITEM_TICKS = 30;

    private ItemPhysicsRegression() {}

    static void itemPhysics() throws Exception {
        World first = makeWorld(ITEM_WORLD);
        loadChunk(first);
        UUID uuid = onWorld(first, () -> {
            first.setPaused(true);
            Store<EntityStore> store = first.getEntityStore().getStore();
            Holder<EntityStore> drop = ItemComponent.generateItemDrop(store, new ItemStack("Rock_Stone", 1),
                    new Vector3d(8.5, ITEM_Y, 8.5), Rotation3f.ZERO, 2f, 0f, 0f);
            setup(drop != null, "Rock_Stone did not make an item drop");
            Ref<EntityStore> ref = store.addEntity(drop, AddReason.SPAWN);
            setup(ref != null && ref.isValid(), "the item drop was not added");
            return store.getComponent(ref, UUIDComponent.getComponentType()).getUuid();
        });
        setup(Universe.get().removeWorld(ITEM_WORLD), "the item world was not removed");
        World world = Universe.get().loadWorld(ITEM_WORLD).get(120, TimeUnit.SECONDS);
        try {
            loadChunk(world);
            Store<EntityStore> store = world.getEntityStore().getStore();
            waitFor(world, () -> store.getExternalData().getRefFromUUID(uuid) != null, "the item did not reload");
            double[] before = onWorld(world, () -> item(store, uuid));
            long until = world.getTick() + ITEM_TICKS;
            waitFor(world, () -> world.getTick() >= until, "the reloaded world did not tick");
            double[] after = onWorld(world, () -> item(store, uuid));
            require(before[0] == 1 && before[1] - after[1] > 0.5,
                    "the reloaded item has " + (before[0] == 1 ? "" : "no ") + "PhysicsValues and went from y "
                            + before[1] + " to y " + after[1] + " in " + ITEM_TICKS + " ticks with vertical velocity "
                            + after[2]);
        } finally {
            world.getWorldConfig().setDeleteOnRemove(true);
            Universe.get().removeWorld(ITEM_WORLD);
        }
    }

    private static double[] item(Store<EntityStore> store, UUID uuid) {
        Ref<EntityStore> ref = store.getExternalData().getRefFromUUID(uuid);
        setup(ref != null && ref.isValid(), "the reloaded item left the store");
        double physics = store.getComponent(ref, PhysicsValues.getComponentType()) != null ? 1 : 0;
        double y = store.getComponent(ref, TransformComponent.getComponentType()).getPosition().y;
        double vy = store.getComponent(ref, Velocity.getComponentType()).getY();
        return new double[] {physics, y, vy};
    }

    static World makeWorld(String name) throws Exception {
        WorldConfig config = new WorldConfig();
        config.setWorldGenProvider(new FlatWorldGenProvider());
        config.setSpawningNPC(false);
        config.setIsSpawnMarkersEnabled(false);
        config.setDeleteOnUniverseStart(true);
        return Universe.get().makeWorld(name, Universe.get().validateWorldPath(name), config).get(120, TimeUnit.SECONDS);
    }

    static void loadChunk(World world) throws Exception {
        world.getChunkStore().getChunkReferenceAsync(ChunkUtil.indexChunk(0, 0), GetChunkFlags.SET_TICKING)
                .get(120, TimeUnit.SECONDS);
        world.getChunkStore().getChunkSectionReferenceAtBlockAsync(8, 2, 8, GetChunkFlags.SET_TICKING).get(120, TimeUnit.SECONDS);
        world.getChunkStore().getChunkSectionReferenceAtBlockAsync(8, (int) ITEM_Y, 8, GetChunkFlags.SET_TICKING).get(120, TimeUnit.SECONDS);
    }

    static <T> T onWorld(World world, Callable<T> task) throws Exception {
        FutureTask<T> run = new FutureTask<>(task);
        world.execute(run);
        return run.get(30, TimeUnit.SECONDS);
    }

    static void waitFor(World world, BooleanSupplier condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (!onWorld(world, condition::getAsBoolean)) {
            setup(System.nanoTime() < deadline, message);
            Thread.sleep(50);
        }
    }
}
