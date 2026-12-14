package com.hypixel.hytale.server.core.entity.entities;
import cc.irori.refixes.early.accessor.PlayerRadiusAccess;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
public class Player {
private static final ComponentType<EntityStore,Player> TYPE=new ComponentType<>();
public ChunkTracker tracker;
private int clientViewRadius=6;
public static ComponentType<EntityStore,Player> getComponentType() {return TYPE;}
public void setClientViewRadius(int clientViewRadius) {synchronized(tracker){this.clientViewRadius=Math.max(0,clientViewRadius);((PlayerRadiusAccess)tracker).refixes$recordViewRadiusWrite();}}
public int getClientViewRadius() {return clientViewRadius;}
}
