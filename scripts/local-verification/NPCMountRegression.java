package local.hyinit.verify;

import static local.hyinit.verify.BackportRegression.require;
import static local.hyinit.verify.BackportRegression.setup;

import com.hypixel.hytale.builtin.mounts.NPCMountComponent;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.FormattedMessage;
import com.hypixel.hytale.protocol.NetworkChannel;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.io.ChannelConnection;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.auth.PlayerAuthentication;
import com.hypixel.hytale.server.core.entity.EntityUtils;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.io.handlers.game.GamePacketHandler;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.BreathingComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.MovementAudioComponent;
import com.hypixel.hytale.server.core.modules.entity.component.PositionDataComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSettings;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems.EntityViewer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.systems.RoleChangeSystem;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.joml.Vector3d;

final class NPCMountRegression {
    private NPCMountRegression() {}

    static final String MOUNT_WORLD = "refixes-mount-stuck";
    static final String RIDER_WORLD = "refixes-mount-rider";
    static final String ARRIVAL_WORLD = "refixes-mount-arrival";
    static final String HORSE = "Tamed_Horse";
    static final String EMPTY_ROLE = "Empty_Role";

    static void mountStuck() throws Exception {
        World world = ItemPhysicsRegression.makeWorld(MOUNT_WORLD);
        Rider rider = rider(new UUID(0x4D4F_554EL, 1), "mount-left");
        try {
            ItemPhysicsRegression.loadChunk(world);
            rider.join(world);
            Store<EntityStore> store = world.getEntityStore().getStore();
            UUID horse = ItemPhysicsRegression.onWorld(world, () -> {
                UUID mounted = mount(store, spawnHorse(store), rider.ref);
                store.getComponent(rider.ref.getReference(), Player.getComponentType()).remove();
                setup(rider.ref.getReference() == null, "the rider did not leave the world");
                return mounted;
            });
            long until = world.getTick() + 40;
            ItemPhysicsRegression.waitFor(world, () -> world.getTick() >= until, "the mount world did not tick");
            Horse state = ItemPhysicsRegression.onWorld(world, () -> state(store, horse));
            if (state.stuck()) throw new AssertionError("Empty_Role with mount state and no interaction");
            setup(state.restored(), "unexpected horse after rider removal: " + state);
        } finally {
            rider.leave();
            Universe.get().removeWorld(MOUNT_WORLD);
        }
    }

    static void mountCrash() throws Exception {
        World from = ItemPhysicsRegression.makeWorld(RIDER_WORLD);
        World to = ItemPhysicsRegression.makeWorld(ARRIVAL_WORLD);
        Rider rider = null;
        try {
            ItemPhysicsRegression.loadChunk(from);
            ItemPhysicsRegression.loadChunk(to);
            rider = rider(new UUID(0x4D4F_554EL, 2), "mount-stays");
            rider.join(from);
            Rider joined = rider;
            Store<EntityStore> fromStore = from.getEntityStore().getStore();
            UUID horse = ItemPhysicsRegression.onWorld(from, () -> mount(fromStore, spawnHorse(fromStore), joined.ref));
            int emptyRole = NPCPlugin.get().getIndex(EMPTY_ROLE);
            ItemPhysicsRegression.waitFor(from, () -> {
                Ref<EntityStore> ref = fromStore.getExternalData().getRefFromUUID(horse);
                return ref != null && fromStore.getComponent(ref, NPCComponent.getComponentType()).getRoleIndex() == emptyRole
                        && fromStore.getComponent(ref, Interactable.getComponentType()) == null;
            }, "the horse was not mounted");
            Store<EntityStore> toStore = to.getEntityStore().getStore();
            Ref<EntityStore> riderRef = joined.ref.getReference();
            setup(riderRef != null && riderRef.getStore() == fromStore, "the rider left the source world");
            CompletableFuture<Void> arrival = new CompletableFuture<>();
            var arrived = arrival.thenApply(ignored -> {
                setup(to.isInThread(), "the teleport did not finish on the arrival world thread");
                Ref<EntityStore> ref = horseRef(toStore, horse);
                return toStore.getComponent(ref, BreathingComponent.getComponentType()).getBreathingSourceRef();
            });
            ItemPhysicsRegression.onWorld(from, () -> {
                Ref<EntityStore> ref = horseRef(fromStore, horse);
                setup(fromStore.getComponent(ref, BreathingComponent.getComponentType()).getBreathingSourceRef()
                        == riderRef, "the horse has no rider");
                Teleport teleport = new Teleport(to, new Vector3d(8.5, 2, 8.5), Rotation3f.ZERO);
                teleport.setOnComplete(arrival);
                fromStore.addComponent(ref, Teleport.getComponentType(), teleport);
                return null;
            });
            Ref<EntityStore> source = arrived.get(60, TimeUnit.SECONDS);
            if (source == null) {
                long until = ItemPhysicsRegression.onWorld(to, to::getTick) + 60;
                ItemPhysicsRegression.waitFor(to, () -> to.getTick() >= until, "the arrival world did not tick");
            } else {
                setup(source == riderRef, "the horse arrived with an unexpected breathing source");
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
                while (to.isAlive() && to.getFailureException() == null) {
                    setup(System.nanoTime() < deadline, "the stale rider did not cause the breathing crash");
                    Thread.sleep(50);
                }
            }
            Throwable failure = to.getFailureException();
            if (source == riderRef && wrongStoreBreathing(failure)) {
                throw new AssertionError("Incorrect store for entity reference during breathing", failure);
            }
            if (failure != null) throw new IllegalStateException("unexpected arrival world failure", failure);
            setup(to.isAlive(), "the arrival world stopped");
            Horse state = ItemPhysicsRegression.onWorld(to, () -> state(toStore, horse));
            setup(state.restored(), "unexpected horse after transfer: " + state);
        } finally {
            if (rider != null) rider.leave();
            Universe.get().removeWorld(RIDER_WORLD);
            if (Universe.get().getWorld(ARRIVAL_WORLD) != null) Universe.get().removeWorld(ARRIVAL_WORLD);
        }
    }

    private static Ref<EntityStore> spawnHorse(Store<EntityStore> store) {
        var spawned = NPCPlugin.get().spawnNPC(store, HORSE, null, new Vector3d(8.5, 2, 8.5), Rotation3f.ZERO);
        setup(spawned != null, "could not spawn " + HORSE);
        return spawned.first();
    }

    private static UUID mount(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef rider) {
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        NPCMountComponent mount = store.ensureAndGetComponent(ref, NPCMountComponent.getComponentType());
        mount.setOriginalRoleName(npc.getRole().getRoleName());
        mount.setOwnerPlayerRef(rider);
        RoleChangeSystem.requestRoleChange(ref, npc.getRole(), NPCPlugin.get().getIndex(EMPTY_ROLE), false, null, null, store);
        return store.getComponent(ref, UUIDComponent.getComponentType()).getUuid();
    }

    static boolean wrongStoreBreathing(Throwable failure) {
        if (!(failure instanceof IllegalStateException)
                || !"Incorrect store for entity reference".equals(failure.getMessage())) return false;
        StackTraceElement[] stack = failure.getStackTrace();
        return stack.length > 0 && stack[0].getClassName().equals(Ref.class.getName())
                && stack[0].getMethodName().equals("validate")
                && Arrays.stream(stack).anyMatch(frame -> frame.getClassName().equals(EntityUtils.class.getName())
                        && frame.getMethodName().equals("processEntityBreathing"));
    }

    record Horse(String role, boolean mounted, boolean interactable) {
        boolean restored() {
            return HORSE.equals(role) && !mounted && interactable;
        }

        boolean stuck() {
            return EMPTY_ROLE.equals(role) && mounted && !interactable;
        }
    }

    private static Ref<EntityStore> horseRef(Store<EntityStore> store, UUID horse) {
        Ref<EntityStore> ref = store.getExternalData().getRefFromUUID(horse);
        setup(ref != null && ref.isValid(), "horse missing from " + store.getExternalData().getWorld().getName());
        return ref;
    }

    private static Horse state(Store<EntityStore> store, UUID horse) {
        Ref<EntityStore> ref = horseRef(store, horse);
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        boolean mounted = store.getComponent(ref, NPCMountComponent.getComponentType()) != null;
        boolean interactable = store.getComponent(ref, Interactable.getComponentType()) != null;
        return new Horse(npc.getRoleName(), mounted, interactable);
    }

    private static Rider rider(UUID uuid, String name) {
        Handler handler = new Handler(uuid, name);
        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
        ChunkTracker tracker = new ChunkTracker();
        PlayerRef ref = new PlayerRef(holder, uuid, name, "en_US", handler, tracker);
        handler.setPlayerRef(ref);
        tracker.setDefaultMaxSectionsPerSecond(ref);
        holder.putComponent(PlayerRef.getComponentType(), ref);
        holder.putComponent(ChunkTracker.getComponentType(), tracker);
        holder.putComponent(UUIDComponent.getComponentType(), new UUIDComponent(uuid));
        holder.ensureComponent(PositionDataComponent.getComponentType());
        holder.ensureComponent(MovementAudioComponent.getComponentType());
        holder.ensureComponent(Invulnerable.getComponentType());
        holder.putComponent(EntityModule.get().getPlayerSettingsComponentType(), PlayerSettings.defaults());
        Player player = holder.ensureAndGetComponent(Player.getComponentType());
        player.init(uuid, ref);
        player.setClientViewRadius(2);
        holder.addComponent(EntityViewer.getComponentType(), new EntityViewer(2 * ChunkUtil.SIZE, handler));
        holder.putComponent(TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(4.5, 2, 4.5), new Rotation3f(0f, 0f, 0f)));
        holder.putComponent(HeadRotation.getComponentType(), new HeadRotation(new Rotation3f(0f, 0f, 0f)));
        return new Rider(ref, handler);
    }

    private record Rider(PlayerRef ref, Handler handler) {
        void join(World world) throws Exception {
            Thread pump = new Thread(() -> {
                while (handler.pump) {
                    handler.clientReady();
                    try {
                        Thread.sleep(20);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }, "refixes-mount-rider-pump");
            pump.setDaemon(true);
            pump.start();
            world.addPlayer(ref, null, false, false).get(120, TimeUnit.SECONDS);
        }

        void leave() throws Exception {
            Ref<EntityStore> entity = ref.getReference();
            if (entity != null) {
                World world = entity.getStore().getExternalData().getWorld();
                ItemPhysicsRegression.onWorld(world, () -> {
                    if (ref.getReference() != null) ref.removeFromStore();
                    return null;
                });
            }
            handler.pump = false;
        }
    }

    private static final class Handler extends GamePacketHandler {
        volatile boolean pump = true;

        private static final ChannelConnection CHANNEL = (ChannelConnection) Proxy.newProxyInstance(
                Handler.class.getClassLoader(), new Class<?>[] {ChannelConnection.class}, (proxy, method, args) -> {
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) return !method.getName().equals("isFromSameOrigin");
                    if (type == String.class) return "synthetic";
                    if (type == CompletableFuture.class) return CompletableFuture.completedFuture(null);
                    if (type == SocketAddress.class) return new InetSocketAddress("127.0.0.1", 1);
                    if (method.getName().equals("execute")) {
                        ((Runnable) args[0]).run();
                        return null;
                    }
                    if (type.isPrimitive() && type != void.class) return 0;
                    return null;
                });

        Handler(UUID uuid, String name) {
            super(CHANNEL, null, new PlayerAuthentication(uuid, name));
        }

        void clientReady() {
            CompletableFuture<Void> future = this.clientReadyForChunksFuture;
            if (future != null) {
                this.clientReadyForChunksFutureStack = null;
                this.clientReadyForChunksFuture = null;
                future.complete(null);
            }
        }

        @Override
        public ChannelConnection getChannel() {
            return CHANNEL;
        }

        @Override
        public ChannelConnection getChannel(NetworkChannel channel) {
            return CHANNEL;
        }

        @Override
        public String getIdentifier() {
            return "item-mount-synthetic";
        }

        @Override
        public void write(ToClientPacket... packets) {}

        @Override
        public void write(ToClientPacket[] packets, ToClientPacket packet) {}

        @Override
        public void write(ToClientPacket packet) {}

        @Override
        public void writeNoCache(ToClientPacket packet) {}

        @Override
        public boolean writePacket(ToClientPacket packet, boolean cache) {
            return true;
        }

        @Override
        public void tryFlush() {}

        @Override
        public void disconnect(Message message) {}

        @Override
        public void disconnect(FormattedMessage message) {}

        @Override
        protected void disconnect0(FormattedMessage message) {}

        @Override
        public boolean isLocalConnection() {
            return true;
        }

        @Override
        public boolean isLANConnection() {
            return true;
        }

        @Override
        public String getSniHostname() {
            return null;
        }

        @Override
        public boolean stillActive() {
            return true;
        }
    }
}
