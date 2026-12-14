package com.hypixel.hytale.server.core;
import java.util.concurrent.CompletableFuture;
public class HytaleServerConfig {
public static final int MAX_VIEW_RADIUS_LIMIT=32;
public static int saves;
private int maxViewRadius=12;
public int getMaxViewRadius() {return maxViewRadius;}
public void setMaxViewRadius(int maxViewRadius) {synchronized(this){this.maxViewRadius=maxViewRadius;}}
public static CompletableFuture<Void> save(HytaleServerConfig config) {saves++;return CompletableFuture.completedFuture(null);}
}
