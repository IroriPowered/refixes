package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;
import static local.hyinit.verify.SectionBackoffRegression.setDeclared;

import cc.irori.refixes.early.EarlyOptions;
import com.hypixel.hytale.assetstore.map.IndexedLookupTableAssetMap;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentRegistry;
import com.hypixel.hytale.component.EmptyResourceStorage;
import com.hypixel.hytale.component.IResourceStorage;
import com.hypixel.hytale.component.NonTicking;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.EffectOp;
import com.hypixel.hytale.protocol.EntityEffectUpdate;
import com.hypixel.hytale.server.core.asset.HytaleAssetStore;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.ApplicationEffects;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.RemovalBehavior;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.livingentity.LivingEntityEffectSystem;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Arrays;
import java.util.Map;

final class EffectRefreshRegression {
    private static final float DT = 1F / 32;

    private static final class Effects extends IndexedLookupTableAssetMap<String, EntityEffect> {
        final EntityEffect hidden = new EntityEffect("Marker");
        final EntityEffect visible = new EntityEffect("Loaded") {
            {
                infinite = true;
                removalBehavior = RemovalBehavior.INFINITE;
                applicationEffects = new ApplicationEffects() {};
            }
        };

        Effects() {
            super(EntityEffect[]::new);
            putAll("probe", EntityEffect.CODEC, Map.of(hidden.getId(), hidden, visible.getId(), visible),
                    Map.of(), Map.of());
        }
    }

    static void run() throws Exception {
        if (!EarlyOptions.isMixinEnabled("MixinEffectRefreshSync")) return;
        Effects effects = new Effects();
        var isolated = HytaleAssetStore.builder(EntityEffect.class, effects)
                .setPath("Entity/Effects")
                .setCodec(EntityEffect.CODEC)
                .setKeyFunction(EntityEffect::getId)
                .setReplaceOnRemove(EntityEffect::new)
                .build();
        var previous = SectionBackoffRegression.fieldValue(EntityEffect.class, null, "STORE");
        setDeclared(EntityEffect.class, null, "STORE", isolated);
        try {
            var fixture = new EffectRefreshRegression(effects);
            fixture.renewalsAndLateViewer();
            fixture.rebasedTimers();
            fixture.removals();
            fixture.restore();
            fixture.frozen();
            System.out.println("[LocalVerify] Effect refresh deadlines, removals, restore and frozen targets PASS");
        } finally {
            setDeclared(EntityEffect.class, null, "STORE", previous);
        }
    }

    private final Effects effects;
    private final int marker;
    private final int loaded;
    private final Store<EntityStore> store;
    private final Ref<EntityStore> ref;
    private final CommandBuffer<EntityStore> buffer;
    private final LivingEntityEffectSystem system = new LivingEntityEffectSystem();
    private EffectControllerComponent controller;
    private ArchetypeChunk<EntityStore> chunk;

    @SuppressWarnings("unchecked")
    private EffectRefreshRegression(Effects effects) throws Exception {
        this.effects = effects;
        marker = effects.getIndex(effects.hidden.getId());
        loaded = effects.getIndex(effects.visible.getId());
        var ctor = Store.class.getDeclaredConstructor(
                ComponentRegistry.class, int.class, Object.class, IResourceStorage.class);
        ctor.setAccessible(true);
        store = (Store<EntityStore>) ctor.newInstance(EntityStore.REGISTRY, 0,
                new EntityStore(SectionBackoffRegression.setupPhaseWorld()), EmptyResourceStorage.get());
        ref = new Ref<>(store, 0);
        var take = Store.class.getDeclaredMethod("takeCommandBuffer");
        take.setAccessible(true);
        buffer = (CommandBuffer<EntityStore>) take.invoke(store);
    }

    private void attach(EffectControllerComponent component, boolean transform, boolean stats, boolean frozen)
            throws Exception {
        controller = component;
        var holder = EntityStore.REGISTRY.newHolder();
        holder.addComponent(EffectControllerComponent.getComponentType(), component);
        if (transform) holder.addComponent(TransformComponent.getComponentType(), new TransformComponent());
        if (stats) holder.addComponent(EntityStatMap.getComponentType(), new EntityStatMap());
        if (frozen) holder.addComponent(EntityStore.REGISTRY.getNonTickingComponentType(), NonTicking.get());
        chunk = new ArchetypeChunk<>(store, holder.getArchetype());
        var position = Ref.class.getDeclaredMethod("setPosition", ArchetypeChunk.class, int.class);
        position.setAccessible(true);
        position.invoke(ref, chunk, chunk.addEntity(ref, holder));
    }

    private void tick() throws Exception {
        World world = store.getExternalData().getWorld();
        if (system.test(EntityStore.REGISTRY, chunk.getArchetype())) system.tick(DT, 0, chunk, store, buffer);
        setDeclared(World.class, world, "tick", world.getTick() + 1);
    }

    private void quietTicks(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            tick();
            expect();
        }
    }

    private void expect(EntityEffectUpdate... expected) {
        EntityEffectUpdate[] actual = controller.consumeChanges();
        require(controller.consumeNetworkOutdated() == (expected.length != 0) && Arrays.equals(actual, expected),
                "unexpected effect changes at tick " + store.getExternalData().getWorld().getTick()
                        + ": expected " + describe(expected) + ", got " + describe(actual));
        controller.clearChanges();
    }

    private static String describe(EntityEffectUpdate[] changes) {
        return Arrays.stream(changes).map(c -> c.type + "(" + c.id + "," + c.remainingTime + "," + c.infinite + ")")
                .toList().toString();
    }

    private EntityEffectUpdate add(float duration) {
        return new EntityEffectUpdate(EffectOp.Add, marker, duration, false, false, null);
    }

    private void overwrite(float duration) {
        require(controller.addEffect(ref, effects.hidden, duration, OverlapBehavior.OVERWRITE, buffer),
                "marker application rejected");
    }

    private void seed(float duration) throws Exception {
        attach(new EffectControllerComponent(), true, true, false);
        overwrite(duration);
        expect(add(duration));
        quietTicks(8);
    }

    private void renewalsAndLateViewer() throws Exception {
        seed(10F);
        overwrite(1F);
        expect(add(1F));
        int broadcasts = 0;
        float first = 1F;
        float late = 0F;
        for (int frame = 1; frame <= 128; frame++) {
            tick();
            first -= DT;
            late -= DT;
            require(first > 0 && (frame <= 10 || late > 0), "viewer deadline expired at frame " + frame);
            if (frame % 8 == 0) overwrite(1F);
            if (frame == 10) {
                var init = controller.createInitUpdates();
                require(init.length == 1 && init[0].equals(add(1F - 2 * DT)), "late viewer got the old timer");
                late = init[0].remainingTime;
                controller.clone();
            }
            var changes = controller.consumeChanges();
            if (changes.length == 0) {
                expect();
            } else {
                float remaining = controller.getActiveEffects().get(marker).getRemainingDuration();
                expect(add(remaining));
                first = late = remaining;
                broadcasts++;
            }
        }
        require(broadcasts < 8, "steady renewals no longer coalesce: " + broadcasts + " of 16 sent");
    }

    private void held() throws Exception {
        seed(1F);
        overwrite(1F);
        expect();
    }

    private void rebasedTimers() throws Exception {
        held();
        overwrite(0.875F);
        expect(add(0.875F));
        quietTicks(24);
        overwrite(1F);
        expect(add(1F));
        quietTicks(28);
        held();
        controller.addEffect(ref, effects.hidden, 1F, OverlapBehavior.EXTEND, buffer);
        expect(add(2F));
        quietTicks(30);
    }

    private void removals() throws Exception {
        held();
        controller.removeEffect(ref, marker, RemovalBehavior.INFINITE, buffer);
        expect(new EntityEffectUpdate(EffectOp.Remove, marker, 1F, false, false, null));
        quietTicks(31);
        tick();
        expect(new EntityEffectUpdate(EffectOp.Remove, marker, 0F, false, false, ""));
        held();
        controller.addInfiniteEffect(ref, marker, effects.hidden, buffer);
        expect(new EntityEffectUpdate(EffectOp.Add, marker, 1F, true, false, null));
        quietTicks(30);
        controller.removeEffect(ref, marker, RemovalBehavior.INFINITE, buffer);
        expect(new EntityEffectUpdate(EffectOp.Remove, marker, 1F, false, false, null));
        quietTicks(28);
        attach(new EffectControllerComponent(), true, true, false);
        controller.addEffect(ref, effects.visible, buffer);
        expect(new EntityEffectUpdate(EffectOp.Add, loaded, 1F, true, false, null));
        controller.removeEffect(ref, loaded, buffer);
        expect(new EntityEffectUpdate(EffectOp.Remove, loaded, 1F, false, false, null));
        quietTicks(31);
        tick();
        expect(new EntityEffectUpdate(EffectOp.Remove, loaded, 0F, false, false, ""));
    }

    private void restore() throws Exception {
        held();
        var codec = EffectControllerComponent.CODEC;
        var saved = codec.encode(controller, ExtraInfo.THREAD_LOCAL.get());
        var restored = codec.decode(saved, ExtraInfo.THREAD_LOCAL.get());
        controller.addActiveEntityEffects(restored.getAllActiveEntityEffects());
        expect(add(1F));
        quietTicks(28);
        attach(codec.decode(saved, ExtraInfo.THREAD_LOCAL.get()), true, true, false);
        expect(add(1F));
        quietTicks(31);
    }

    private void frozen() throws Exception {
        for (int missing = 0; missing < 3; missing++) {
            seed(1F);
            attach(controller, missing != 0, missing != 1, missing == 2);
            overwrite(1F);
            expect(add(1F));
            quietTicks(32);
            overwrite(1F);
            expect(add(1F));
        }
    }
}
