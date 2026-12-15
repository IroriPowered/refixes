package cc.irori.refixes.util;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.packets.setup.ViewRadius;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems.EntityViewer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

public final class EntityViewRadius {
    private EntityViewRadius() {}

    public static void sync(PlayerRef playerRef, Player player) {
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            return;
        }
        EntityViewer viewer = ref.getStore().getComponent(ref, EntityViewer.getComponentType());
        if (viewer != null) {
            viewer.viewRadiusBlocks = player.getViewRadius() * ChunkUtil.SIZE;
        }
    }

    public static void syncAll() {
        for (World world : Universe.get().getWorlds().values()) {
            try {
                world.execute(() -> syncWorld(world));
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static void syncWorld(World world) {
        int maxBlocks = HytaleServer.get().getConfig().getMaxViewRadius() * ChunkUtil.SIZE;
        for (PlayerRef playerRef : world.getPlayerRefs()) {
            Ref<EntityStore> ref = playerRef.getReference();
            if (ref == null || !ref.isValid()) {
                continue;
            }
            Store<EntityStore> store = ref.getStore();
            Player player = store.getComponent(ref, Player.getComponentType());
            EntityViewer viewer = store.getComponent(ref, EntityViewer.getComponentType());
            if (player == null || viewer == null) {
                continue;
            }
            viewer.viewRadiusBlocks = player.getViewRadius() * ChunkUtil.SIZE;
            playerRef.getPacketHandler().writeNoCache(new ViewRadius(maxBlocks));
        }
    }
}
