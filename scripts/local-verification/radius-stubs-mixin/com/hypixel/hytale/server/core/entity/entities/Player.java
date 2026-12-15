package com.hypixel.hytale.server.core.entity.entities;
import cc.irori.refixes.early.accessor.PlayerRadiusAccess;
import cc.irori.refixes.early.accessor.PlayerViewRadiusAccess;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
public class Player implements PlayerViewRadiusAccess {
private static final ComponentType<EntityStore,Player> TYPE=new ComponentType<>();
public ChunkTracker tracker;
public boolean chunkStreaming;
private boolean restoringView;
private int clientViewRadius=6;
public static ComponentType<EntityStore,Player> getComponentType() {return TYPE;}
public void setClientViewRadius(int clientViewRadius) {
    synchronized(tracker) {
        this.clientViewRadius=Math.max(0,clientViewRadius);
        if (chunkStreaming && !restoringView) tracker.setMinLoadedRadius(getViewRadius()+1);
        ((PlayerRadiusAccess)tracker).refixes$recordViewRadiusWrite();
    }
}
public void refixes$restoreClientViewRadius(int radius) {
    restoringView=true;
    try {setClientViewRadius(radius);} finally {restoringView=false;}
}
public int getClientViewRadius() {return clientViewRadius;}
public int getViewRadius() {return Math.clamp(clientViewRadius,0,com.hypixel.hytale.server.core.HytaleServer.get().getConfig().getMaxViewRadius());}
}
