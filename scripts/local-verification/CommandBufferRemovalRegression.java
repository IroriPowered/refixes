package com.hypixel.hytale.component;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public final class CommandBufferRemovalRegression {
    private CommandBufferRemovalRegression() {}

    public static final class Marker implements Component<Object> {
        @Override
        public Component<Object> clone() {
            return new Marker();
        }
    }

    public static void assertPatched() throws Exception {
        ComponentRegistry<Object> registry = new ComponentRegistry<>();
        ComponentType<Object, Marker> type = registry.registerComponent(Marker.class, Marker::new);
        Store<Object> store = registry.addStore(new Object(), EmptyResourceStorage.get());
        ComponentRegistry<Object> otherRegistry = new ComponentRegistry<>();
        ComponentType<Object, Marker> otherType = otherRegistry.registerComponent(Marker.class, Marker::new);
        Store<Object> other = otherRegistry.addStore(new Object(), EmptyResourceStorage.get());
        Method queued = CommandBuffer.class.getDeclaredMethod(
                "lambda$removeEntity$0", Ref.class, RemoveReason.class, Throwable.class, Store.class);
        queued.setAccessible(true);

        StringBuilder failures = new StringBuilder();
        Ref<Object> ref = store.addEntity(Archetype.of(type), AddReason.SPAWN);
        Throwable source = new Throwable("queued removal");
        check(failures, () -> {
            invoke(queued, ref, source, store);
            try {
                ref.validate();
                throw new AssertionError("Queued removal left the entity valid");
            } catch (IllegalStateException removed) {
                if (removed.getCause() != source) {
                    throw new AssertionError("Queued removal dropped its proxy source: " + removed.getCause());
                }
            }
        });
        check(failures, () -> invoke(queued, ref, new Throwable("repeated removal"), store));
        Ref<Object> foreign = other.addEntity(Archetype.of(otherType), AddReason.SPAWN);
        check(failures, () -> {
            invoke(queued, foreign, new Throwable("foreign removal"), store);
            if (!foreign.isValid()) throw new AssertionError("Queued removal removed an entity from another store");
        });
        check(failures, CommandBufferRemovalRegression::missingComponentWarningsDoNotHoldPluginClasses);
        if (!failures.isEmpty()) throw new AssertionError(failures.toString());
    }

    public static final class GenerationMarker implements Component<Object> {
        @Override
        public Component<Object> clone() {
            return new GenerationMarker();
        }
    }

    private static final class Generation extends ClassLoader {
        private Generation() {
            super(CommandBufferRemovalRegression.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(GenerationMarker.class.getName())) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded != null) return loaded;
                try (var input = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    byte[] bytes = input.readAllBytes();
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (java.io.IOException failure) {
                    throw new ClassNotFoundException(name, failure);
                }
            }
        }
    }

    private static void missingComponentWarningsDoNotHoldPluginClasses() throws Exception {
        java.util.concurrent.CopyOnWriteArrayList<java.util.logging.LogRecord> records =
                new java.util.concurrent.CopyOnWriteArrayList<>();
        com.hypixel.hytale.logger.backend.HytaleLoggerBackend.subscribe(records);
        java.lang.ref.WeakReference<Class<?>> first;
        try {
            first = removeMissingTwice(new Generation());
            removeMissingTwice(new Generation());
        } finally {
            com.hypixel.hytale.logger.backend.HytaleLoggerBackend.unsubscribe(records);
        }
        long warnings = records.stream()
                .filter(record -> String.valueOf(record.getMessage()).contains("Ignored a queued removeComponent"))
                .count();
        if (warnings != 2) {
            throw new AssertionError("Each plugin generation of a component type must warn once, saw " + warnings);
        }
        records.clear();
        for (int attempt = 0; attempt < 50 && first.get() != null; attempt++) {
            System.gc();
            Thread.sleep(20);
        }
        if (first.get() != null) {
            throw new AssertionError("A missing-component warning kept an unloaded plugin's component class reachable");
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static java.lang.ref.WeakReference<Class<?>> removeMissingTwice(ClassLoader loader) throws Exception {
        Class<?> marker = loader.loadClass(GenerationMarker.class.getName());
        if (marker == GenerationMarker.class) throw new AssertionError("The plugin generation reused the test class");
        ComponentRegistry<Object> registry = new ComponentRegistry<>();
        ComponentType<Object, Marker> present = registry.registerComponent(Marker.class, Marker::new);
        java.util.function.Supplier<Component<Object>> create = () -> {
            try {
                return (Component<Object>) marker.getConstructor().newInstance();
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException(failure);
            }
        };
        ComponentType missing = registry.registerComponent((Class) marker, (java.util.function.Supplier) create);
        Store<Object> store = registry.addStore(new Object(), EmptyResourceStorage.get());
        Ref<Object> ref = store.addEntity(Archetype.of(present), AddReason.SPAWN);
        Method queued = CommandBuffer.class.getDeclaredMethod(
                "lambda$removeComponent$0", Ref.class, ComponentType.class, Store.class);
        queued.setAccessible(true);
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                queued.invoke(null, ref, missing, store);
            } catch (InvocationTargetException failure) {
                throw new AssertionError("Queued removal of a missing component threw", failure.getCause());
            }
        }
        if (!ref.isValid()) throw new AssertionError("Queued removal of a missing component removed the entity");
        java.lang.reflect.Field holders = ComponentRegistry.class.getDeclaredField("holderReferenceThread");
        holders.setAccessible(true);
        Thread holderThread = (Thread) holders.get(registry);
        holderThread.interrupt();
        holderThread.join(10_000);
        return new java.lang.ref.WeakReference<>(marker);
    }

    private interface Check {
        void run() throws Exception;
    }

    private static void check(StringBuilder failures, Check check) {
        try {
            check.run();
        } catch (Throwable failure) {
            failures.append(System.lineSeparator()).append(failure).append(" cause=").append(failure.getCause());
        }
    }

    private static void invoke(Method queued, Ref<Object> ref, Throwable source, Store<Object> store)
            throws Exception {
        try {
            queued.invoke(null, ref, RemoveReason.REMOVE, source, store);
        } catch (InvocationTargetException failure) {
            throw new AssertionError("Queued removal threw for " + source.getMessage(), failure.getCause());
        }
    }
}
