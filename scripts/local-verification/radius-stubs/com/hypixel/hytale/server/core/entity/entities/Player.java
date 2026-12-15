package com.hypixel.hytale.server.core.entity.entities;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
public class Player {
private static final ComponentType<EntityStore,Player> TYPE=new ComponentType<>();
public ChunkTracker tracker;
public boolean chunkStreaming;
private int clientViewRadius=6;
public static ComponentType<EntityStore,Player> getComponentType() {return TYPE;}
public void setClientViewRadius(int clientViewRadius) {this.clientViewRadius=Math.max(0,clientViewRadius);}
public int getClientViewRadius() {return clientViewRadius;}
public int getViewRadius() {return Math.clamp(clientViewRadius,0,com.hypixel.hytale.server.core.HytaleServer.get().getConfig().getMaxViewRadius());}
}
