package cc.irori.refixes.early.util;

import cc.irori.refixes.early.mixin.MixinQuicheNativeAccess;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

public final class QuicheCalls {
    private static final MethodHandle IS_DRAINING;
    private static final MethodHandle STREAM_CAPACITY;

    static {
        SymbolLookup lookup = MixinQuicheNativeAccess.refixes$lookup();
        IS_DRAINING = downcall(
                lookup,
                "quiche_conn_is_draining",
                FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN, ValueLayout.ADDRESS));
        STREAM_CAPACITY = downcall(
                lookup,
                "quiche_conn_stream_capacity",
                FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
    }

    private static final class InitialWindow {
        static final MethodHandle SET = downcall(
                MixinQuicheNativeAccess.refixes$lookup(),
                "quiche_config_set_initial_congestion_window_packets",
                FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
    }

    private QuicheCalls() {}

    private static MethodHandle downcall(SymbolLookup lookup, String name, FunctionDescriptor descriptor) {
        MemorySegment symbol =
                lookup.find(name).orElseThrow(() -> new UnsatisfiedLinkError("libquiche does not export " + name));
        return Linker.nativeLinker().downcallHandle(symbol, descriptor);
    }

    public static boolean connIsDraining(MemorySegment conn) {
        try {
            return (boolean) IS_DRAINING.invokeExact(conn);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static long connStreamCapacity(MemorySegment conn, long streamId) {
        try {
            return (long) STREAM_CAPACITY.invokeExact(conn, streamId);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static void configSetInitialCongestionWindowPackets(MemorySegment config, long packets) {
        try {
            InitialWindow.SET.invokeExact(config, packets);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    private static RuntimeException rethrow(Throwable failure) {
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
        throw new IllegalStateException(failure);
    }
}
