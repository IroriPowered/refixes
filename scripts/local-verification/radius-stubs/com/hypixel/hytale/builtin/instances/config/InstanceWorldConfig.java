package com.hypixel.hytale.builtin.instances.config;
import com.hypixel.hytale.builtin.instances.removal.RemovalCondition;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
public class InstanceWorldConfig {
private RemovalCondition[] removalConditions={};
public static InstanceWorldConfig get(WorldConfig config) {return config.instance;}
public RemovalCondition[] getRemovalConditions() {return removalConditions;}
public void setRemovalConditions(RemovalCondition... removalConditions) {this.removalConditions=removalConditions;}
}
