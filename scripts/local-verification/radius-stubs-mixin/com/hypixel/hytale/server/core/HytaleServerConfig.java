package com.hypixel.hytale.server.core;
import cc.irori.refixes.early.accessor.ServerViewRadiusAccess;
import java.util.concurrent.CompletableFuture;
public class HytaleServerConfig implements ServerViewRadiusAccess {
public static final int MAX_VIEW_RADIUS_LIMIT=32;
public static int saves;
private int maxViewRadius=12;
private long revision;
public int getMaxViewRadius() {return maxViewRadius;}
public void setMaxViewRadius(int maxViewRadius) {synchronized(this){this.maxViewRadius=maxViewRadius;revision++;}}
public synchronized long refixes$getViewRadiusRevision() {return revision;}
public static CompletableFuture<Void> save(HytaleServerConfig config) {saves++;return CompletableFuture.completedFuture(null);}
}
