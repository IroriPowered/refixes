package com.hypixel.hytale.server.core.universe.world;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Collection;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
public class World implements cc.irori.refixes.early.accessor.WorldPauseOwnerAccess {
private final String name;
private final Store<EntityStore> store=new Store<>(new EntityStore(this));
private final LinkedBlockingQueue<Runnable> queue=new LinkedBlockingQueue<>();
public final Collection<PlayerRef> players=new CopyOnWriteArrayList<>();
private final WorldConfig config=new WorldConfig();
private boolean paused;
public World(String name) {this.name=name;}
public String getName() {return name;}
public WorldConfig getWorldConfig() {return config;}
public Store<EntityStore> getEntityStore() {return store;}
public Collection<PlayerRef> getPlayerRefs() {return players;}
public int getPlayerCount() {return players.size();}
public boolean isStarted() {return true;}
public boolean isPaused() {return paused;}
private Object pauseOwner;
public void setPaused(boolean paused) {pauseOwner=null;this.paused=paused;}
public void refixes$setPaused(boolean paused,Object owner) {setPaused(paused);pauseOwner=paused?owner:null;}
public boolean refixes$isPausedBy(Object owner) {return owner!=null&&pauseOwner==owner&&paused;}
public void execute(Runnable action) {queue.add(action);}
public void drain() {Runnable action;while((action=queue.poll())!=null) action.run();}
}
