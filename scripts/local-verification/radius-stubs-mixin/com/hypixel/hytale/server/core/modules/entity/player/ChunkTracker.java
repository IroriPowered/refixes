package com.hypixel.hytale.server.core.modules.entity.player;
import cc.irori.refixes.early.accessor.PlayerRadiusAccess;
import java.util.concurrent.atomic.AtomicLong;
public class ChunkTracker implements PlayerRadiusAccess {
public static final int MIN_LOADED_RADIUS=2;
public static final int MAX_HOT_LOADED_RADIUS=8;
private static final AtomicLong SEQUENCE=new AtomicLong();
private int minLoadedRadius=MIN_LOADED_RADIUS;
private int maxHotLoadedRadius=MAX_HOT_LOADED_RADIUS;
private long hotRevision,minRevision,viewRevision;
public int getMinLoadedRadius() {return minLoadedRadius;}
public synchronized void setMinLoadedRadius(int minLoadedRadius) {this.minLoadedRadius=minLoadedRadius;minRevision=SEQUENCE.incrementAndGet();}
public int getMaxHotLoadedRadius() {return maxHotLoadedRadius;}
public synchronized void setMaxHotLoadedRadius(int maxHotLoadedRadius) {this.maxHotLoadedRadius=maxHotLoadedRadius;hotRevision=SEQUENCE.incrementAndGet();}
public synchronized long refixes$getHotRadiusRevision() {return hotRevision;}
public synchronized void refixes$restoreHotRadiusRevision(long revision) {hotRevision=revision;}
public synchronized long refixes$getMinRadiusRevision() {return minRevision;}
public synchronized long refixes$getViewRadiusRevision() {return viewRevision;}
public synchronized void refixes$recordViewRadiusWrite() {viewRevision=SEQUENCE.incrementAndGet();}
}
