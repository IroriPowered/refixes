package com.hypixel.hytale.server.core.modules.entity.tracker;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
public class EntityTrackerSystems {
public static class EntityViewer {
private static final ComponentType<EntityStore,EntityViewer> TYPE=new ComponentType<>();
public int viewRadiusBlocks;
public EntityViewer(int viewRadiusBlocks) {this.viewRadiusBlocks=viewRadiusBlocks;}
public static ComponentType<EntityStore,EntityViewer> getComponentType() {return TYPE;}
}
}
