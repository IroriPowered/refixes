package com.hypixel.hytale.server.core.modules.entity.player;
public class ChunkTracker {
public static final int MIN_LOADED_RADIUS=2;
public static final int MAX_HOT_LOADED_RADIUS=8;
private int minLoadedRadius=MIN_LOADED_RADIUS;
private int maxHotLoadedRadius=MAX_HOT_LOADED_RADIUS;
public int getMinLoadedRadius() {return minLoadedRadius;}
public void setMinLoadedRadius(int minLoadedRadius) {this.minLoadedRadius=minLoadedRadius;}
public int getMaxHotLoadedRadius() {return maxHotLoadedRadius;}
public void setMaxHotLoadedRadius(int maxHotLoadedRadius) {this.maxHotLoadedRadius=maxHotLoadedRadius;}
}
