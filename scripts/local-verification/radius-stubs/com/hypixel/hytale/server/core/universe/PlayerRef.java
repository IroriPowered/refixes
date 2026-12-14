package com.hypixel.hytale.server.core.universe;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.UUID;
public final class PlayerRef {
private final UUID uuid=UUID.randomUUID();
private final ChunkTracker tracker;
public final Transform transform=new Transform(0,64,0);
public final Rotation3f head=new Rotation3f(0,0,0);
public volatile Ref<EntityStore> reference;
public PlayerRef(ChunkTracker tracker) {this.tracker=tracker;}
public UUID getUuid() {return uuid;}
public String getUsername() {return "player-"+uuid;}
public ChunkTracker getChunkTracker() {return tracker;}
public Ref<EntityStore> getReference() {return reference;}
public Transform getTransform() {return transform;}
public Rotation3f getHeadRotation() {return head;}
}
