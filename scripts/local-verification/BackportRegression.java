package local.hyinit.verify;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.ShutdownReason;
import com.hypixel.hytale.server.core.asset.common.BlockyAnimationCache;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.StateData;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.asset.type.itemanimation.config.ItemPlayerAnimations;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.InteractionEffects;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.none.simple.SendMessageInteraction;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import com.hypixel.hytale.assetstore.AssetExtraInfo;
import com.hypixel.hytale.server.core.asset.type.responsecurve.ScaledResponseCurve;
import com.hypixel.hytale.server.core.asset.type.responsecurve.ScaledXResponseCurve;
import com.hypixel.hytale.server.npc.decisionmaker.core.conditions.SelfStatPercentageCondition;
import com.hypixel.hytale.codec.exception.CodecValidationException;
import com.hypixel.hytale.logger.HytaleLogger;
import org.bson.BsonDocument;
import com.hypixel.hytale.server.core.asset.type.fluid.FiniteFluidTicker;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.asset.type.fluid.FluidTicker;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.ChangeStatBehaviour;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.ValueType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.InteractionManager;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.ChangeStatBaseInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.ChangeStatInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.util.InteractionTarget;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.TargetUtil;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import com.hypixel.hytale.assetstore.map.AssetMapWithIndexes;
import com.hypixel.hytale.builtin.buildertools.scriptedbrushes.BrushConfig;
import com.hypixel.hytale.builtin.buildertools.scriptedbrushes.BrushConfigEditStore;
import com.hypixel.hytale.builtin.buildertools.utils.Material;
import com.hypixel.hytale.builtin.triggervolumes.EntityTargetType;
import com.hypixel.hytale.builtin.triggervolumes.effect.TriggerContext;
import com.hypixel.hytale.builtin.triggervolumes.effect.TriggerEffect;
import com.hypixel.hytale.builtin.triggervolumes.effect.TriggerEventType;
import com.hypixel.hytale.builtin.triggervolumes.effect.builtin.ControlDoorsEffect;
import com.hypixel.hytale.builtin.triggervolumes.effect.builtin.ReplaceBlockTypeEffect;
import com.hypixel.hytale.builtin.triggervolumes.manager.VolumeEntry;
import com.hypixel.hytale.builtin.triggervolumes.shape.BoxShape;
import com.hypixel.hytale.math.data.Int3OpenHashSet;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.cosmetics.CosmeticsModule;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import org.joml.Vector3d;
import org.joml.Vector3i;

public final class BackportRegression {
    private BackportRegression() {}

    public static void observeBoot(HytaleServer server) {
        JsonObject checks = new JsonObject();
        check(checks, "stateAlias", BackportRegression::stateAlias);
        check(checks, "animationWait", BackportRegression::animationWait);
        check(checks, "missingCurve", BackportRegression::missingCurve);
        check(checks, "targetSky", BackportRegression::targetSky);
        check(checks, "changeStatTarget", BackportRegression::changeStatTarget);
        check(checks, "fluidDrain", BackportRegression::fluidDrain);
        check(checks, "triggerAnyY", BackportRegression::triggerAnyY);
        check(checks, "skinTone", BackportRegression::skinTone);
        check(checks, "brushFluid", BackportRegression::brushFluid);
        try {
            Files.writeString(Path.of("backport-result.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(checks));
            JsonObject boot = new JsonObject();
            boot.addProperty("status", "booted");
            Files.writeString(Path.of("boot-result.json"), boot.toString());
            System.out.println("[LocalVerify] Backport checks: " + checks);
        } catch (Throwable failure) {
            failure.printStackTrace();
            server.shutdownServer(ShutdownReason.CRASH);
        }
    }

    private static void check(JsonObject checks, String name, Check check) {
        String outcome;
        try {
            check.run();
            outcome = "pass";
        } catch (AssertionError failure) {
            failure.printStackTrace();
            outcome = "fail: " + failure.getMessage();
        } catch (Throwable failure) {
            failure.printStackTrace();
            outcome = "error: " + failure;
        }
        checks.addProperty(name, outcome);
    }

    private interface Check {
        void run() throws Exception;
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void setup(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    @SuppressWarnings("unchecked")
    private static void stateAlias() throws Exception {
        Constructor<StateData> constructor = StateData.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Field stateToBlock = StateData.class.getDeclaredField("stateToBlock");
        stateToBlock.setAccessible(true);
        String[][][] cases = {
            {{"Open", "Block_Open"}, {"Ajar", "Block_Open"}},
            {{"Ajar", "Block_Open"}, {"Open", "Block_Open"}},
            {{"Lit", "Block_Lit"}, {StateData.NULL_STATE_ID, "Block_Lit"}},
            {{StateData.NULL_STATE_ID, "Block_Lit"}, {"Lit", "Block_Lit"}},
        };
        String[] expected = {"Ajar", "Ajar", "Lit", "Lit"};
        for (int i = 0; i < cases.length; i++) {
            Map<String, String> states = new LinkedHashMap<>();
            for (String[] entry : cases[i]) states.put(entry[0], entry[1]);
            StateData data = constructor.newInstance();
            stateToBlock.set(data, states);
            StateData.CODEC.afterDecode(data, new ExtraInfo());
            String block = cases[i][0][1];
            String state = data.getStateForBlock(block);
            require(expected[i].equals(state), "states " + states.keySet() + " resolve " + block + " to " + state
                    + ", expected " + expected[i]);
        }
    }

    private static void animationWait() throws Exception {
        String setId = null;
        String animationId = null;
        com.hypixel.hytale.protocol.ItemAnimation itemAnimation = null;
        double length = 0;
        search:
        for (var set : ItemPlayerAnimations.getAssetMap().getAssetMap().values()) {
            for (var entry : set.getAnimations().entrySet()) {
                if (entry.getValue().firstPerson == null) continue;
                var animation = BlockyAnimationCache.getNow(entry.getValue().firstPerson);
                if (animation == null || animation.getDurationSeconds() <= 0) continue;
                setId = set.getId();
                animationId = entry.getKey();
                itemAnimation = entry.getValue();
                length = animation.getDurationSeconds();
                break search;
            }
        }
        setup(itemAnimation != null, "no first-person item animation with a length in the assets");
        Interaction interaction = new SendMessageInteraction("Refixes_Backport_AnimationWait", "probe");
        Constructor<InteractionEffects> effectsConstructor = InteractionEffects.class.getDeclaredConstructor();
        effectsConstructor.setAccessible(true);
        InteractionEffects effects = effectsConstructor.newInstance();
        set(InteractionEffects.class, effects, "itemPlayerAnimationsId", setId);
        set(InteractionEffects.class, effects, "itemAnimationId", animationId);
        set(Interaction.class, interaction, "effects", effects);
        Method duration = Interaction.class.getDeclaredMethod("getAnimationDuration", Item.class);
        duration.setAccessible(true);
        float speed = itemAnimation.speed;
        try {
            for (float probe : new float[] {2, 0.5f, 0}) {
                itemAnimation.speed = probe;
                double expected = length / (probe != 0 ? probe : 1);
                double actual = (Double) duration.invoke(interaction, (Object) null);
                require(Math.abs(actual - expected) < 1e-6, setId + "/" + animationId + " of " + length + " s at Speed "
                        + probe + " waits " + actual + " s, expected " + expected + " s");
            }
        } finally {
            itemAnimation.speed = speed;
        }
    }

    private static void missingCurve() {
        setup(ScaledResponseCurve.CODEC != null, "ScaledResponseCurve has no codec");
        BsonDocument scaled = BsonDocument.parse(
                "{\"ResponseCurve\": \"Refixes_Backport_Missing_Curve\", \"XRange\": [0, 10]}");
        BsonDocument condition = BsonDocument.parse(
                "{\"Curve\": \"Refixes_Backport_Missing_Curve\", \"Stat\": \"Health\"}");
        java.util.List<String> failures = new java.util.ArrayList<>();
        for (Runnable decode : new Runnable[] {
            () -> decodeFails("ScaledXResponseCurve",
                    () -> ScaledXResponseCurve.CODEC.decode(scaled, extraInfo(ScaledResponseCurve.class))),
            () -> decodeFails("SelfStatPercentageCondition",
                    () -> SelfStatPercentageCondition.CODEC.decode(condition, extraInfo(SelfStatPercentageCondition.class)))
        }) {
            try {
                decode.run();
            } catch (AssertionError failure) {
                failures.add(failure.getMessage());
            }
        }
        require(failures.isEmpty(), String.join("; ", failures));
    }

    private static AssetExtraInfo<String> lastInfo;

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static AssetExtraInfo<String> extraInfo(Class type) {
        lastInfo = new AssetExtraInfo<>(new AssetExtraInfo.Data(type, "Refixes_Backport_Curve_Probe", null));
        return lastInfo;
    }

    private static void decodeFails(String label, java.util.function.Supplier<Object> decode) {
        Object decoded;
        try {
            decoded = decode.get();
        } catch (RuntimeException failure) {
            throw new AssertionError(label + " with a missing response curve threw while it decoded: " + failure, failure);
        }
        require(decoded != null, label + " with a missing response curve decoded to null");
        try {
            lastInfo.getValidationResults().logOrThrowValidatorExceptions(HytaleLogger.forEnclosingClass());
        } catch (CodecValidationException expected) {
            return;
        }
        throw new AssertionError(label + " with a missing response curve passed asset validation");
    }

    private static void targetSky() throws Exception {
        World world = Universe.get().getDefaultWorld();
        setup(world != null, "no default world");
        ChunkStore chunks = world.getChunkStore();
        double y = ChunkUtil.HEIGHT + 10.5;
        FutureTask<String> cast = new FutureTask<>(() -> {
            StringBuilder hits = new StringBuilder();
            Object block = TargetUtil.getTargetBlock(chunks, (blockId, fluidId) -> blockId != 0, 0.5, y, 0.5, 1, 0, 0, 20);
            if (block != null) hits.append(" getTargetBlock=").append(block);
            Object origin = TargetUtil.getTargetBlockOrigin(chunks, (blockId, fluidId) -> blockId == 0, 0.5, y, 0.5, 1, 0, 0, 20);
            if (origin != null) hits.append(" getTargetBlockOrigin=").append(origin);
            Object location = TargetUtil.getTargetLocation(chunks, blockId -> blockId != 0, 0.5, y, 0.5, 1, 0, 0, 20);
            if (location != null) hits.append(" getTargetLocation=").append(location);
            return hits.toString();
        });
        world.execute(cast);
        String hits = cast.get(10, TimeUnit.SECONDS);
        require(hits.isEmpty(), "a ray at y " + y + ", above the world's top, hit:" + hits);
    }

    private static void changeStatTarget() throws Exception {
        World world = Universe.get().getDefaultWorld();
        setup(world != null, "no default world");
        FutureTask<String> run = new FutureTask<>(() -> {
            Store<EntityStore> store = world.getEntityStore().getStore();
            Ref<EntityStore> user = statEntity(store);
            Ref<EntityStore> target = statEntity(store);
            try {
                int health = DefaultEntityStatTypes.getHealth();
                EntityStatMap userStats = store.getComponent(user, EntityStatMap.getComponentType());
                EntityStatMap targetStats = store.getComponent(target, EntityStatMap.getComponentType());
                setup(userStats.get(health) != null, "no Health stat on the probe entity");
                userStats.setStatValue(health, 50);
                targetStats.setStatValue(health, 50);

                ChangeStatInteraction interaction = allocate(ChangeStatInteraction.class);
                Int2FloatOpenHashMap change = new Int2FloatOpenHashMap();
                change.put(health, -10);
                set(ChangeStatBaseInteraction.class, interaction, "entityStats", change);
                set(ChangeStatBaseInteraction.class, interaction, "valueType", ValueType.Absolute);
                set(ChangeStatBaseInteraction.class, interaction, "changeStatBehaviour", ChangeStatBehaviour.Add);
                set(ChangeStatBaseInteraction.class, interaction, "entityTarget", InteractionTarget.TARGET);

                CommandBuffer<EntityStore> commandBuffer = takeCommandBuffer(store);
                InteractionManager manager = allocate(InteractionManager.class);
                set(InteractionManager.class, manager, "commandBuffer", commandBuffer);
                InteractionContext context = InteractionContext.forProxyEntity(manager, user, user, store);
                context.getMetaStore().putMetaObject(Interaction.TARGET_ENTITY, target);
                Method firstRun = ChangeStatInteraction.class.getDeclaredMethod(
                        "firstRun", InteractionType.class, InteractionContext.class, CooldownHandler.class);
                firstRun.setAccessible(true);
                firstRun.invoke(interaction, InteractionType.Primary, context, null);
                Method consume = CommandBuffer.class.getDeclaredMethod("consume");
                consume.setAccessible(true);
                consume.invoke(commandBuffer);
                return "user " + userStats.get(health).get() + ", target " + targetStats.get(health).get();
            } finally {
                store.removeEntity(user, RemoveReason.REMOVE);
                store.removeEntity(target, RemoveReason.REMOVE);
            }
        });
        world.execute(run);
        String healths = run.get(10, TimeUnit.SECONDS);
        require(healths.equals("user 50.0, target 40.0"), "Health -10 on Entity: Target left " + healths
                + ", expected user 50.0, target 40.0");
    }

    private static Ref<EntityStore> statEntity(Store<EntityStore> store) {
        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
        EntityStatMap stats = new EntityStatMap();
        stats.update();
        holder.addComponent(EntityStatMap.getComponentType(), stats);
        return store.addEntity(holder, AddReason.SPAWN);
    }

    @SuppressWarnings("unchecked")
    private static CommandBuffer<EntityStore> takeCommandBuffer(Store<EntityStore> store) throws Exception {
        Method take = Store.class.getDeclaredMethod("takeCommandBuffer");
        take.setAccessible(true);
        return (CommandBuffer<EntityStore>) take.invoke(store);
    }

    static <T> T allocate(Class<T> type) throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Method allocate = unsafeClass.getMethod("allocateInstance", Class.class);
        return type.cast(allocate.invoke(theUnsafe.get(null), type));
    }

    private static void triggerAnyY() throws Exception {
        World world = Universe.get().addWorld(TRIGGER_WORLD, "Void", "RocksDb").get(60, TimeUnit.SECONDS);
        try {
            ChunkStore chunks = world.getChunkStore();
            int y = 600;
            chunks.getChunkReferenceAsync(ChunkUtil.indexChunk(0, 0)).get(120, TimeUnit.SECONDS);
            Ref<ChunkStore> section = chunks.getChunkSectionReferenceAtBlockAsync(0, y, 0).get(120, TimeUnit.SECONDS);
            setup(section != null, "the void world has no section at y " + y);
            int stone = BlockType.getAssetMap().getIndex("Rock_Stone");
            int dirt = BlockType.getAssetMap().getIndex("Soil_Dirt");
            int door = BlockType.getAssetMap().getIndex("Furniture_Crude_Door");
            setup(stone != AssetMapWithIndexes.NOT_FOUND && dirt != AssetMapWithIndexes.NOT_FOUND
                            && door != AssetMapWithIndexes.NOT_FOUND,
                    "Rock_Stone, Soil_Dirt or Furniture_Crude_Door is missing from the assets");
            FutureTask<String> run = new FutureTask<>(() -> {
                BlockOperations.setBlock(chunks, section, 0, y, 0, stone, BlockType.getAssetMap().getAsset(stone),
                        RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE);
                BlockOperations.setBlock(chunks, section, 1, y, 0, door, BlockType.getAssetMap().getAsset(door),
                        RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE);
                Store<EntityStore> store = world.getEntityStore().getStore();
                List<String> failures = new ArrayList<>();
                ReplaceBlockTypeEffect replace = new ReplaceBlockTypeEffect();
                set(ReplaceBlockTypeEffect.class, replace, "fromBlockTypes", new String[] {"Rock_Stone"});
                set(ReplaceBlockTypeEffect.class, replace, "toBlockType", "Soil_Dirt");
                ControlDoorsEffect doors = new ControlDoorsEffect();
                for (TriggerEffect effect : List.of(replace, doors)) {
                    VolumeEntry volume = new VolumeEntry("refixes-any-y", TRIGGER_WORLD, new Vector3d(0.5, y + 0.5, 0.5),
                            new BoxShape(new Vector3d(-0.4), new Vector3d(1.4, 0.4, 0.4)), new ArrayList<>(List.of(effect)),
                            EnumSet.of(EntityTargetType.PLAYER), true);
                    try {
                        effect.execute(new TriggerContext(null, store, TriggerEventType.ENTER, volume));
                    } catch (RuntimeException failure) {
                        failures.add(effect.getClass().getSimpleName() + " at y " + y + " threw " + failure);
                    }
                }
                BlockSection blocks = chunks.getStore().getComponent(section, BlockSection.getComponentType());
                if (blocks.get(0, y, 0) != dirt) failures.add("Replace Block Type left block " + blocks.get(0, y, 0)
                        + " at y " + y + ", expected Soil_Dirt " + dirt);
                return String.join("; ", failures);
            });
            world.execute(run);
            String failures = run.get(30, TimeUnit.SECONDS);
            require(failures.isEmpty(), failures);
        } finally {
            Universe.get().removeWorld(TRIGGER_WORLD);
        }
    }

    private static final String TRIGGER_WORLD = "refixes-trigger-any-y";

    private static void skinTone() {
        CosmeticsModule cosmetics = CosmeticsModule.get();
        PlayerSkin skin = cosmetics.generateRandomSkin(new Random(1));
        skin.bodyCharacteristic = "Default.Refixes_Unknown_Tone";
        try {
            cosmetics.validateSkin(skin);
        } catch (CosmeticsModule.InvalidSkinException expected) {
            return;
        } catch (RuntimeException failure) {
            throw new AssertionError("skin validation of a body with an unknown tone threw " + failure, failure);
        }
        throw new AssertionError("a body with an unknown tone passed skin validation");
    }

    private static void brushFluid() throws Exception {
        World world = Universe.get().getDefaultWorld();
        setup(world != null, "no default world");
        ChunkStore chunks = world.getChunkStore();
        int x = 4, y = 100, z = 4;
        chunks.getChunkReferenceAsync(ChunkUtil.indexChunk(0, 0)).get(120, TimeUnit.SECONDS);
        Ref<ChunkStore> section = chunks.getChunkSectionReferenceAtBlockAsync(x, y, z).get(120, TimeUnit.SECONDS);
        setup(section != null, "the default world has no section at y " + y);
        int stone = BlockType.getAssetMap().getIndex("Rock_Stone");
        int water = Fluid.getAssetMap().getIndex("Water_Source");
        setup(stone != AssetMapWithIndexes.NOT_FOUND && water != AssetMapWithIndexes.NOT_FOUND,
                "Rock_Stone or Water_Source is missing from the assets");
        FutureTask<String> run = new FutureTask<>(() -> {
            BlockType old = BlockType.getAssetMap().getAsset(
                    chunks.getStore().getComponent(section, BlockSection.getComponentType()).get(x, y, z));
            BlockOperations.setBlock(chunks, section, x, y, z, stone, BlockType.getAssetMap().getAsset(stone),
                    RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE);
            try {
                BrushConfig config = new BrushConfig();
                config.beginExecution(new Vector3i(x, y, z), false, InteractionType.Primary);
                BrushConfigEditStore edit = new BrushConfigEditStore(new Int3OpenHashSet(), config, world, null, null);
                byte level = (byte) Fluid.getAssetMap().getAsset(water).getMaxFluidLevel();
                boolean placed = edit.setMaterialWithFiller(x, y, z, Material.fluid(water, level));
                edit.flushCurrentEditsToPrevious();
                int block = edit.getBlock(x, y, z);
                int fluid = edit.getFluid(x, y, z);
                return placed && block == BlockType.EMPTY_ID && fluid == water ? ""
                        : "placing Water_Source over Rock_Stone gave placed " + placed + ", block " + block
                                + ", fluid " + fluid + ", expected an empty block with fluid " + water;
            } finally {
                int oldId = old == null ? BlockType.EMPTY_ID : BlockType.getAssetMap().getIndex(old.getId());
                BlockOperations.setBlock(chunks, section, x, y, z, oldId, old == null ? BlockType.EMPTY : old,
                        RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE);
            }
        });
        world.execute(run);
        String failure = run.get(30, TimeUnit.SECONDS);
        require(failure.isEmpty(), failure);
    }

    private static void fluidDrain() throws Exception {
        Fluid fluid = null;
        for (Fluid candidate : Fluid.getAssetMap().getAssetMap().values()) {
            if (candidate.getTicker() instanceof FiniteFluidTicker && candidate.getMaxFluidLevel() > 2) {
                fluid = candidate;
                break;
            }
        }
        setup(fluid != null, "no finite fluid in the assets");
        int fluidId = Fluid.getAssetMap().getIndex(fluid.getId());
        byte max = (byte) fluid.getMaxFluidLevel();
        java.util.List<String> failures = new java.util.ArrayList<>();
        try {
            FluidColumn column = new FluidColumn();
            int y = 10;
            column.fluid.setFluid(8, y - 1, 8, fluidId, max);
            column.fluid.setFluid(8, y, 8, fluidId, max);
            column.fluid.setFluid(8, y + 1, 8, fluidId, (byte) 2);
            int before = column.total(fluidId);
            column.spread(fluid, fluidId, y);
            int after = column.total(fluidId);
            if (after != before || column.fluid.getFluidId(8, y + 1, 8) != Fluid.EMPTY_ID
                    || column.fluid.getFluidLevel(8, y, 8) != max - 2) {
                failures.add(fluid.getId() + " drain under a level 2 top block changed the total from " + before
                        + " to " + after + ", left " + column.fluid.getFluidLevel(8, y + 1, 8) + " above and "
                        + column.fluid.getFluidLevel(8, y, 8) + " in the drained block");
            }
        } catch (Throwable failure) {
            failures.add("drain threw " + failure);
        }
        try {
            FluidColumn column = new FluidColumn();
            int top = ChunkUtil.SIZE - 1;
            column.fluid.setFluid(8, top, 8, fluidId, max);
            column.spread(fluid, fluidId, top);
            if (column.fluid.getFluidId(8, top, 8) != Fluid.EMPTY_ID || column.fluid.getFluidLevel(8, top - 1, 8) != max) {
                failures.add("a full block at the section top did not fall with the section above missing");
            }
        } catch (Throwable failure) {
            Throwable cause = failure instanceof java.lang.reflect.InvocationTargetException wrapped ? wrapped.getCause() : failure;
            failures.add("a full block at the section top with the section above missing threw " + cause);
        }
        require(failures.isEmpty(), String.join("; ", failures));
    }

    private static final class FluidColumn {
        final FluidSection fluid = new FluidSection();
        final BlockSection blocks = new BlockSection();
        final FiniteFluidTicker ticker;
        final FluidTicker.Accessor accessor = new FluidTicker.Accessor() {
            @Override
            public FluidSection getFluidSection(int cx, int cy, int cz) {
                return cx == 0 && cy == 0 && cz == 0 ? fluid : null;
            }

            @Override
            public BlockSection getBlockSection(int cx, int cy, int cz) {
                return cx == 0 && cy == 0 && cz == 0 ? blocks : null;
            }

            @SuppressWarnings("removal")
            @Override
            public void setBlock(int x, int y, int z, int blockId) {
                throw new UnsupportedOperationException();
            }
        };

        FluidColumn() throws Exception {
            fluid.load(0, 0, 0);
            Constructor<FiniteFluidTicker> constructor = FiniteFluidTicker.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            ticker = constructor.newInstance();
        }

        void spread(Fluid type, int fluidId, int y) throws Exception {
            Method spread = FiniteFluidTicker.class.getDeclaredMethod("spread", World.class, long.class,
                    FluidTicker.Accessor.class, FluidSection.class, BlockSection.class, Fluid.class, int.class,
                    byte.class, int.class, int.class, int.class);
            spread.setAccessible(true);
            spread.invoke(ticker, null, 0L, accessor, fluid, blocks, type, fluidId, fluid.getFluidLevel(8, y, 8), 8, y, 8);
        }

        int total(int fluidId) {
            int total = 0;
            for (int y = 0; y < ChunkUtil.SIZE; y++) {
                for (int z = 0; z < ChunkUtil.SIZE; z++) {
                    for (int x = 0; x < ChunkUtil.SIZE; x++) {
                        if (fluid.getFluidId(x, y, z) == fluidId) total += fluid.getFluidLevel(x, y, z);
                    }
                }
            }
            return total;
        }
    }

    static void set(Class<?> owner, Object target, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
