package com.hypixel.hytale.server.core.universe;
import com.hypixel.hytale.server.core.universe.world.World;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
public final class Universe {
private static final Universe INSTANCE=new Universe();
public final Map<String,World> worlds=new ConcurrentHashMap<>();
public final Collection<PlayerRef> players=new CopyOnWriteArrayList<>();
public static Universe get() {return INSTANCE;}
public Map<String,World> getWorlds() {return worlds;}
public World getWorld(String name) {return worlds.get(name.toLowerCase(Locale.ROOT));}
public Collection<PlayerRef> getPlayers() {return players;}
public PlayerRef getPlayer(UUID uuid) {for(PlayerRef p:players) if(p.getUuid().equals(uuid)) return p;return null;}
}
