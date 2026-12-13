package cc.irori.refixes.early.util;

import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

public final class NPCActivationRecoveryV08 {

    private NPCActivationRecoveryV08() {}

    public static void capture(Holder<EntityStore> holder) {
        NPCActivationRecovery.capture(holder, saved -> {
            TransformComponent transform = holder.getComponent(TransformComponent.getComponentType());
            TransformComponent savedTransform = saved.getComponent(TransformComponent.getComponentType());
            if (transform != null && savedTransform != null) {
                savedTransform.setStorageState(transform.getStorageState());
            }
        });
    }
}
