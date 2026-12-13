package local.tl;

import com.hypixel.hytale.protocol.FormattedMessage;
import com.hypixel.hytale.protocol.NetworkChannel;
import com.hypixel.hytale.protocol.io.ChannelConnection;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.CompletableFuture;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.auth.PlayerAuthentication;
import com.hypixel.hytale.server.core.io.handlers.game.GamePacketHandler;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public class TlHandler extends GamePacketHandler {
    public final AtomicInteger disconnects = new AtomicInteger();
    public volatile String lastDisconnect;
    public volatile boolean active = true;

    static final ChannelConnection CHANNEL = (ChannelConnection) Proxy.newProxyInstance(
            TlHandler.class.getClassLoader(), new Class<?>[] {ChannelConnection.class}, (proxy, method, args) -> {
                Class<?> t = method.getReturnType();
                if (t == boolean.class) return !method.getName().equals("isFromSameOrigin");
                if (t == String.class) return "synthetic";
                if (t == CompletableFuture.class) return CompletableFuture.completedFuture(null);
                if (t == SocketAddress.class) return new InetSocketAddress("127.0.0.1", 1);
                if (method.getName().equals("execute")) {
                    ((Runnable) args[0]).run();
                    return null;
                }
                if (t.isPrimitive() && t != void.class) return 0;
                return null;
            });

    public TlHandler(UUID uuid, String name) {
        super(CHANNEL, null, new PlayerAuthentication(uuid, name));
    }

    @Override
    public ChannelConnection getChannel() {
        return CHANNEL;
    }

    @Override
    public ChannelConnection getChannel(NetworkChannel channel) {
        return CHANNEL;
    }

    public void clientReady() {
        CompletableFuture<Void> f = this.clientReadyForChunksFuture;
        if (f != null) {
            this.clientReadyForChunksFutureStack = null;
            this.clientReadyForChunksFuture = null;
            f.complete(null);
        }
    }

    @Override
    public String getIdentifier() {
        return "tl-synthetic";
    }

    @Override
    public void write(ToClientPacket... packets) {
        for (ToClientPacket p : packets) Net.out(p);
    }

    @Override
    public void write(ToClientPacket[] packets, ToClientPacket packet) {
        for (ToClientPacket p : packets) Net.out(p);
        Net.out(packet);
    }

    @Override
    public void write(ToClientPacket packet) {
        Net.out(packet);
    }

    @Override
    public void writeNoCache(ToClientPacket packet) {
        Net.out(packet);
    }

    @Override
    public boolean writePacket(ToClientPacket packet, boolean cache) {
        Net.out(packet);
        return true;
    }

    @Override
    public void tryFlush() {}

    @Override
    public void disconnect(Message message) {
        disconnects.incrementAndGet();
        lastDisconnect = String.valueOf(message);
    }

    @Override
    public void disconnect(FormattedMessage message) {
        disconnects.incrementAndGet();
        lastDisconnect = String.valueOf(message);
    }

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
        return active;
    }
}
