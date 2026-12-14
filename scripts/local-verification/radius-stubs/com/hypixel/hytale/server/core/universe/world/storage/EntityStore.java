package com.hypixel.hytale.server.core.universe.world.storage;
import com.hypixel.hytale.server.core.universe.world.World;
public final class EntityStore {
private final World world;
public EntityStore(World world) {this.world=world;}
public World getWorld() {return world;}
}
