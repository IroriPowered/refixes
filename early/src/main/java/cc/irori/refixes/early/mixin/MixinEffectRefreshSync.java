package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.EffectRefreshScheduler;
import cc.irori.refixes.early.util.EffectRefreshTimer;
import cc.irori.refixes.early.util.PatchCounters;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.EffectOp;
import com.hypixel.hytale.protocol.EntityEffectUpdate;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.entity.effect.ActiveEntityEffect;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EffectControllerComponent.class)
public abstract class MixinEffectRefreshSync implements EffectRefreshScheduler {
    @Unique
    private ObjectArrayList<EffectRefreshTimer> refixes$timers;

    @Shadow
    @Final
    protected Int2ObjectMap<ActiveEntityEffect> activeEffects;

    @Shadow
    private void addChange(EntityEffectUpdate update) {}

    @WrapWithCondition(
            method =
                    "addEffect(Lcom/hypixel/hytale/component/Ref;ILcom/hypixel/hytale/server/core/asset/type/entityeffect/config/EntityEffect;FLcom/hypixel/hytale/server/core/asset/type/entityeffect/config/OverlapBehavior;Lcom/hypixel/hytale/component/ComponentAccessor;Lcom/hypixel/hytale/component/Ref;)Z",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/entity/effect/EffectControllerComponent;addChange(Lcom/hypixel/hytale/protocol/EntityEffectUpdate;)V",
                            ordinal = 0),
            require = 1,
            allow = 1)
    private boolean refixes$sendRefresh(
            EffectControllerComponent self,
            EntityEffectUpdate update,
            @Local(argsOnly = true, ordinal = 0) Ref<EntityStore> ref,
            @Local(argsOnly = true) EntityEffect effect,
            @Local(argsOnly = true) ComponentAccessor<EntityStore> accessor,
            @Local(argsOnly = true) OverlapBehavior overlapBehavior) {
        if (PatchCounters.ENABLED) PatchCounters.EFFECT_REFRESH_SYNC.countReached();
        if (overlapBehavior != OverlapBehavior.OVERWRITE) return true;
        int index = refixes$timerIndex(update.id);
        if (index < 0
                || EntityEffect.getAssetMap().getAsset(update.id) != effect
                || !EffectRefreshTimer.canTrack(effect, activeEffects.get(update.id))) return true;

        var archetype = accessor.getArchetype(ref);
        if (!archetype.contains(TransformComponent.getComponentType())
                || !archetype.contains(EntityStatMap.getComponentType())
                || archetype.contains(EntityStore.REGISTRY.getNonTickingComponentType())
                || accessor.getParent(ref) != null
                || accessor.getComponent(ref, EffectControllerComponent.getComponentType()) != self
                || !refixes$timers
                        .get(index)
                        .hold(update, accessor.getExternalData().getWorld())) {
            return true;
        }
        if (PatchCounters.ENABLED) PatchCounters.EFFECT_REFRESH_SYNC.countEffect();
        return false;
    }

    @Inject(method = "addChange", at = @At("HEAD"), require = 1)
    private void refixes$advertised(EntityEffectUpdate update, CallbackInfo ci) {
        int index = refixes$timerIndex(update.id);
        if (update.type == EffectOp.Add
                && !update.infinite
                && update.remainingTime > 0F
                && Float.isFinite(update.remainingTime)
                && !update.debuff
                && update.statusEffectIcon == null) {
            ActiveEntityEffect entry = activeEffects.get(update.id);
            if (EffectRefreshTimer.canTrack(EntityEffect.getAssetMap().getAsset(update.id), entry)) {
                EffectRefreshTimer timer;
                if (index < 0) {
                    if (refixes$timers == null) refixes$timers = new ObjectArrayList<>(1);
                    timer = new EffectRefreshTimer(update.id);
                    refixes$timers.add(timer);
                } else {
                    timer = refixes$timers.get(index);
                }
                timer.advertised(update.remainingTime);
                return;
            }
        }
        if (index >= 0) refixes$timers.remove(index);
    }

    @Override
    public void refixes$resendBeforeViewersExpire(float dt, World world) {
        if (refixes$timers == null) return;
        for (int i = refixes$timers.size() - 1; i >= 0; i--) {
            EffectRefreshTimer timer = refixes$timers.get(i);
            ActiveEntityEffect entry = activeEffects.get(timer.id);
            if (entry == null || entry.isInfinite() || entry.getRemainingDuration() <= 0F) {
                refixes$timers.remove(i);
                continue;
            }
            EntityEffectUpdate due = timer.tick(entry.getRemainingDuration(), dt, world.getTick());
            if (due != null
                    && EffectRefreshTimer.canTrack(EntityEffect.getAssetMap().getAsset(timer.id), entry)) {
                addChange(due);
            }
        }
    }

    @Unique
    private int refixes$timerIndex(int id) {
        if (refixes$timers != null) {
            for (int i = 0; i < refixes$timers.size(); i++) {
                if (refixes$timers.get(i).id == id) return i;
            }
        }
        return -1;
    }
}
