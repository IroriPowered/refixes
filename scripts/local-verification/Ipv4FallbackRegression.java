package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.io.ServerListener;
import com.hypixel.hytale.server.core.io.ServerManager;
import com.hypixel.hytale.server.core.io.transport.QUICTransport;
import com.hypixel.hytale.server.core.io.transport.Transport;
import com.hypixel.hytale.server.core.io.transport.TransportType;
import com.hypixel.hytale.server.core.plugin.PluginBase;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.StandardProtocolFamily;
import java.nio.channels.DatagramChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class Ipv4FallbackRegression {
    private static final int RECORDED_PORT = 5520;
    private static final int TIMEOUT_SECONDS = 30;
    private static String check = "entry";

    private Ipv4FallbackRegression() {}

    public static void verify() {
        JsonObject result = new JsonObject();
        boolean ipv6 = Boolean.parseBoolean(System.getProperty("ipv4-fallback.ipv6"));
        result.addProperty("ipv6", ipv6);
        try {
            require(Thread.currentThread().getContextClassLoader().getClass().getName()
                            .equals("cc.irori.hyinit.mixin.HyinitClassLoader"),
                    "The fixture did not enter the real Hyinit classloader");
            check = "host";
            require(canOpenIpv6() == ipv6, ipv6
                    ? "This JVM cannot open an IPv6 socket, so the dual-stack run cannot run on this host"
                    : "This JVM can still open an IPv6 socket, so it does not simulate a host without IPv6");
            check = "quic-transport";
            QUICTransport transport = new QUICTransport();
            try {
                bindAndClose(transport, new InetSocketAddress("0.0.0.0", 0));
                if (ipv6) bindAndClose(transport, new InetSocketAddress("::", 0));
            } finally {
                transport.shutdown();
            }
            check = "server-manager-bind";
            List<InetSocketAddress> requested = wildcardBind();
            JsonArray binds = new JsonArray();
            requested.forEach(address -> binds.add(address.toString()));
            result.add("binds", binds);
            List<InetSocketAddress> expected = ipv6
                    ? List.of(new InetSocketAddress("::", 0), new InetSocketAddress("0.0.0.0", RECORDED_PORT),
                            new InetSocketAddress("::1", RECORDED_PORT))
                    : List.of(new InetSocketAddress("0.0.0.0", 0));
            require(requested.equals(expected), "ServerManager.bind(*:0) asked for " + requested + ", expected " + expected);
            result.addProperty("status", "passed");
            Files.writeString(Path.of("ipv4-fallback-result.json"), result + "\n");
            System.out.println("[Ipv4FallbackRegression] PASS " + result);
            System.exit(0);
        } catch (Throwable failure) {
            result.addProperty("status", "failed");
            result.addProperty("check", check);
            result.addProperty("error", failure.toString());
            try {
                StringWriter trace = new StringWriter();
                failure.printStackTrace(new PrintWriter(trace));
                result.addProperty("trace", trace.toString());
                Files.writeString(Path.of("ipv4-fallback-result.json"), result + "\n");
            } catch (Exception reportingFailure) {
                failure.addSuppressed(reportingFailure);
            }
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private static boolean canOpenIpv6() {
        try (var ignored = DatagramChannel.open(StandardProtocolFamily.INET6)) {
            return true;
        } catch (UnsupportedOperationException | IOException e) {
            return false;
        }
    }

    private static void bindAndClose(QUICTransport transport, InetSocketAddress address) throws Exception {
        ServerListener listener = transport.bind(address).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        require(listener.localAddress() instanceof InetSocketAddress bound && bound.getPort() != 0,
                "QUICTransport bound " + address + " to " + listener.localAddress());
        listener.close().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private static List<InetSocketAddress> wildcardBind() throws Exception {
        List<InetSocketAddress> requested = new CopyOnWriteArrayList<>();
        ServerManager manager = (ServerManager) allocate(ServerManager.class);
        set(PluginBase.class, manager, "logger", HytaleLogger.get("Ipv4FallbackRegression"));
        set(ServerManager.class, manager, "listeners", new CopyOnWriteArrayList<ServerListener>());
        set(ServerManager.class, manager, "transport", new Transport() {
            @Override
            public TransportType getType() {
                return TransportType.QUIC;
            }

            @Override
            public CompletableFuture<ServerListener> bind(InetSocketAddress address) {
                requested.add(address);
                return CompletableFuture.completedFuture(
                        new Recorded(new InetSocketAddress(address.getAddress(), RECORDED_PORT)));
            }

            @Override
            public void shutdown() {}
        });
        int port = manager.bind(new InetSocketAddress(0)).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        require(port == RECORDED_PORT, "ServerManager.bind(*:0) returned port " + port);
        return new ArrayList<>(requested);
    }

    private record Recorded(SocketAddress localAddress) implements ServerListener {
        @Override
        public Future<Void> close() {
            return CompletableFuture.completedFuture(null);
        }
    }

    private static void set(Class<?> owner, Object target, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object allocate(Class<?> type) throws Exception {
        Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafeType.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return unsafeType.getMethod("allocateInstance", Class.class).invoke(singleton.get(null), type);
    }
}
