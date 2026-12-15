package com.hypixel.hytale.server.core;
import java.util.concurrent.CompletableFuture;
public class HytaleServerConfig {
public static final int MAX_VIEW_RADIUS_LIMIT=32;
public static int saves;
public static int savedRadius;
public static boolean failSave;
public final CompletableFuture<Integer> saveStarted=new CompletableFuture<>();
public CompletableFuture<Void> saveGate;
public HytaleServerConfig() {}
public HytaleServerConfig(int loadedRadius) {maxViewRadius=loadedRadius;}
private int maxViewRadius=12;
public int getMaxViewRadius() {return maxViewRadius;}
public void setMaxViewRadius(int maxViewRadius) {synchronized(this){this.maxViewRadius=maxViewRadius;}}
public static CompletableFuture<Void> save(HytaleServerConfig config) {
    if (Thread.holdsLock(config)) throw new AssertionError("save under config monitor");
    saves++;
    if (failSave) return CompletableFuture.failedFuture(new java.io.IOException("save failed"));
    int radius=config.getMaxViewRadius();
    if (config.saveGate!=null) {
        config.saveStarted.complete(radius);
        return config.saveGate.thenRun(() -> savedRadius=radius);
    }
    savedRadius=radius;
    return CompletableFuture.completedFuture(null);
}
}
