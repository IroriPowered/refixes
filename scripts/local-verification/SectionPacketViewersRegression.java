package local.hyinit.verify;

import com.hypixel.hytale.builtin.audio.systems.MusicEmitterSystems;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.BlockParticleEvent;
import com.hypixel.hytale.protocol.BlockPosition;
import com.hypixel.hytale.protocol.NetworkChannel;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.io.ChannelConnection;
import com.hypixel.hytale.protocol.packets.world.SetBlockAnimationSpeeds;
import com.hypixel.hytale.protocol.packets.world.SetBlockMusicEmitter;
import com.hypixel.hytale.protocol.packets.world.SpawnBlockParticleSystem;
import com.hypixel.hytale.protocol.packets.world.SpawnFluidParticleSystem;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.protocol.FormattedMessage;
import com.hypixel.hytale.server.core.auth.PlayerAuthentication;
import com.hypixel.hytale.server.core.io.handlers.game.GamePacketHandler;
import com.hypixel.hytale.server.core.modules.blockanimation.BlockAnimationModule;
import com.hypixel.hytale.server.core.modules.entity.player.ChunkTracker;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class SectionPacketViewersRegression {
    private static final int SECTION_Y = 3;
    private static final double X = 8.5, Y = SECTION_Y * 32 + 4.5, Z = 8.5;

    private SectionPacketViewersRegression() {}

    public static Map<String, String> run(World world) throws Exception {
        world.getChunkStore().getChunkReferenceAsync(ChunkUtil.indexChunk(0, 0), GetChunkFlags.SET_TICKING)
                .get(120, TimeUnit.SECONDS);
        Ref<ChunkStore> section = world.getChunkStore()
                .getChunkSectionReferenceAtBlockAsync((int) X, (int) Y, (int) Z)
                .get(120, TimeUnit.SECONDS);
        if (section == null) throw new AssertionError("Section 0, " + SECTION_Y + ", 0 did not load");
        Map<String, String> results = new java.util.LinkedHashMap<>();
        FutureTask<Void> task = new FutureTask<>(() -> {
            check(world, section, results);
            return null;
        });
        world.execute(task);
        task.get(60, TimeUnit.SECONDS);
        System.out.println("[LocalVerify] Section packet viewers regression PASS " + results);
        return results;
    }

    private static void check(World world, Ref<ChunkStore> section, Map<String, String> results) throws Exception {
        Recorder handler = new Recorder();
        ChunkTracker tracker = new ChunkTracker();
        UUID uuid = new UUID(0x5345_4354L, 8);
        PlayerRef viewer = new PlayerRef(EntityStore.REGISTRY.newHolder(), uuid, "section-viewer", "en_US", handler, tracker);
        Object column = readyColumn(tracker);
        @SuppressWarnings("unchecked")
        Map<UUID, PlayerRef> players = (Map<UUID, PlayerRef>) field(World.class, "players").get(world);
        players.put(uuid, viewer);
        try {
            List<String> leaked = sendAll(world, section, viewer, handler);
            if (!leaked.isEmpty()) {
                throw new AssertionError("A player with the column but not section y " + SECTION_Y
                        + " loaded received: " + leaked);
            }
            results.put("columnOnly", "none sent");
            loadedSections(column).add(SECTION_Y);
            List<String> delivered = sendAll(world, section, viewer, handler);
            List<String> expected = List.of("blockParticle", "gridBlockParticle", "playerBlockParticle", "fluidParticle",
                    "blockAnimation", "musicEmitter");
            if (!delivered.equals(expected)) {
                throw new AssertionError("A player with section y " + SECTION_Y + " loaded received " + delivered
                        + ", expected " + expected);
            }
            results.put("sectionLoaded", String.join(",", delivered));
        } finally {
            players.remove(uuid, viewer);
        }
    }

    private static List<String> sendAll(World world, Ref<ChunkStore> section, PlayerRef viewer, Recorder handler)
            throws Exception {
        handler.packets.clear();
        var notifications = world.getNotificationHandler();
        List<String> received = new ArrayList<>();
        notifications.sendBlockParticle(X, Y, Z, 1, BlockParticleEvent.Walk);
        take(handler, SpawnBlockParticleSystem.class, "blockParticle", received);
        notifications.sendBlockParticle(world.getChunkStore(), X, Y, Z, 1, BlockParticleEvent.Walk);
        take(handler, SpawnBlockParticleSystem.class, "gridBlockParticle", received);
        notifications.sendBlockParticle(viewer, X, Y, Z, 1, BlockParticleEvent.Walk);
        take(handler, SpawnBlockParticleSystem.class, "playerBlockParticle", received);
        notifications.sendFluidParticle(X, Y, Z, 1, BlockParticleEvent.Walk);
        take(handler, SpawnFluidParticleSystem.class, "fluidParticle", received);
        replicateAnimation(world, section);
        take(handler, SetBlockAnimationSpeeds.class, "blockAnimation", received);
        pushMusicEmitter(world);
        take(handler, SetBlockMusicEmitter.class, "musicEmitter", received);
        if (!handler.packets.isEmpty()) throw new AssertionError("Unexpected packets: " + handler.packets);
        return received;
    }

    private static void take(Recorder handler, Class<?> type, String name, List<String> received) {
        boolean any = handler.packets.removeIf(type::isInstance);
        if (any) received.add(name);
    }

    private static void replicateAnimation(World world, Ref<ChunkStore> section) throws Exception {
        Store<ChunkStore> store = world.getChunkStore().getStore();
        BlockAnimationModule module = BlockAnimationModule.get();
        var animationType = module.getBlockAnimationSectionComponentType();
        var dirtyType = module.getDirtySectionsResourceType();
        boolean added = store.getComponent(section, animationType) == null;
        store.ensureAndGetComponent(section, animationType);
        try {
            store.getResource(dirtyType).add(section);
            Class<?> systemType = Class.forName(
                    "com.hypixel.hytale.server.core.modules.blockanimation.BlockAnimationSystems$ReplicateChanges");
            Constructor<?> constructor = systemType.getDeclaredConstructors()[0];
            constructor.setAccessible(true);
            Object system = constructor.newInstance(animationType, dirtyType);
            Method tick = systemType.getMethod("tick", float.class, int.class, Store.class);
            tick.setAccessible(true);
            tick.invoke(system, 0f, 0, store);
        } finally {
            if (added) store.removeComponent(section, animationType);
        }
    }

    private static void pushMusicEmitter(World world) throws Exception {
        BlockPosition position = new BlockPosition((int) X, (int) Y, (int) Z);
        SetBlockMusicEmitter packet = new SetBlockMusicEmitter(0, position, null, 0L);
        for (Method method : MusicEmitterSystems.class.getDeclaredMethods()) {
            if (!method.getName().equals("pushToViewers")) continue;
            method.setAccessible(true);
            Class<?> where = method.getParameterTypes()[2];
            Object location;
            if (where == long.class) {
                location = ChunkUtil.indexChunk(ChunkUtil.chunkCoordinate((int) X), ChunkUtil.chunkCoordinate((int) Z));
            } else {
                Constructor<?> record = where.getDeclaredConstructor(BlockPosition.class, int.class, int.class, int.class);
                record.setAccessible(true);
                location = record.newInstance(position, ChunkUtil.chunkCoordinate((int) X), SECTION_Y,
                        ChunkUtil.chunkCoordinate((int) Z));
            }
            method.invoke(null, world, null, location, packet);
            return;
        }
        throw new AssertionError("MusicEmitterSystems.pushToViewers not found");
    }

    private static Object readyColumn(ChunkTracker tracker) throws Exception {
        Class<?> columnType = Class.forName(ChunkTracker.class.getName() + "$TrackedColumn");
        Constructor<?> constructor = columnType.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object column = constructor.newInstance();
        Class<?> stateType = Class.forName(ChunkTracker.class.getName() + "$ColumnState");
        Object ready = null;
        for (Object state : stateType.getEnumConstants()) if (state.toString().equals("READY")) ready = state;
        field(columnType, "state").set(column, ready);
        @SuppressWarnings("unchecked")
        Map<Long, Object> columns = (Map<Long, Object>) field(ChunkTracker.class, "trackedColumns").get(tracker);
        columns.put(ChunkUtil.indexChunk(0, 0), column);
        if (!tracker.isLoaded(ChunkUtil.indexChunk(0, 0)) || tracker.isLoaded(0, SECTION_Y, 0)) {
            throw new AssertionError("Synthetic tracker must have the column but not the section");
        }
        return column;
    }

    @SuppressWarnings("unchecked")
    private static java.util.Set<Integer> loadedSections(Object column) throws Exception {
        return (java.util.Set<Integer>) field(column.getClass(), "loadedSections").get(column);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static final class Recorder extends GamePacketHandler {
        final List<ToClientPacket> packets = new CopyOnWriteArrayList<>();

        private static final ChannelConnection CHANNEL = (ChannelConnection) Proxy.newProxyInstance(
                Recorder.class.getClassLoader(), new Class<?>[] {ChannelConnection.class}, (proxy, method, args) -> {
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) return !method.getName().equals("isFromSameOrigin");
                    if (type == String.class) return "synthetic";
                    if (type == CompletableFuture.class) return CompletableFuture.completedFuture(null);
                    if (type == SocketAddress.class) return new InetSocketAddress("127.0.0.1", 1);
                    if (type.isPrimitive() && type != void.class) return 0;
                    return null;
                });

        Recorder() {
            super(CHANNEL, null, new PlayerAuthentication(new UUID(0x5345_4354L, 8), "section-viewer"));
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
            return "section-viewer-synthetic";
        }

        @Override
        public void write(ToClientPacket... packets) {
            this.packets.addAll(List.of(packets));
        }

        @Override
        public void write(ToClientPacket[] packets, ToClientPacket packet) {
            this.packets.addAll(List.of(packets));
            this.packets.add(packet);
        }

        @Override
        public void write(ToClientPacket packet) {
            packets.add(packet);
        }

        @Override
        public void writeNoCache(ToClientPacket packet) {
            packets.add(packet);
        }

        @Override
        public boolean writePacket(ToClientPacket packet, boolean cache) {
            packets.add(packet);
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
