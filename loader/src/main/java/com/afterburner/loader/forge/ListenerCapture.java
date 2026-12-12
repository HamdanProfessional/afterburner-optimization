package com.afterburner.loader.forge;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.listener.EventListener;
import net.minecraftforge.eventbus.api.listener.ObjBooleanBiConsumer;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.unsafe.UnsafeHacks;

final class ListenerCapture {
    private final Map<EventBus<?>, Set<EventListener>> before = new IdentityHashMap<>();

    private ListenerCapture() {}

    static ListenerCapture snapshot() {
        final ListenerCapture capture = new ListenerCapture();
        for (final EventBus<?> bus : globalBuses()) {
            capture.before.put(bus, identitySet(listeners(bus)));
        }
        return capture;
    }

    List<EventListener> added(final EventBus<?> bus) {
        final Set<EventListener> old = before.getOrDefault(bus, Set.of());
        final List<EventListener> added = new ArrayList<>();
        for (final EventListener listener : listeners(bus)) {
            if (!old.contains(listener)) {
                added.add(listener);
            }
        }
        return added;
    }

    boolean hasAdded(final EventBus<?> bus) {
        return !added(bus).isEmpty();
    }

    int removeAdded(final Set<Module> modules) {
        int removed = 0;
        for (final EventBus<?> bus : globalBuses()) {
            final List<EventListener> added = added(bus);
            if (added.isEmpty()) {
                continue;
            }
            final Set<EventListener> drop = Collections.newSetFromMap(new IdentityHashMap<>());
            for (final EventListener listener : added) {
                final Module owner = owner(listener);
                if (isLegacy(listener) || owner == null || modules.contains(owner)) {
                    drop.add(listener);
                }
            }
            if (drop.isEmpty()) {
                continue;
            }
            final List<EventListener> main = backingList(bus);
            synchronized (main) {
                main.removeIf(drop::contains);
                monitorList(bus).removeIf(drop::contains);
                call(bus, "invalidateInvoker");
            }
            removed += drop.size();
        }
        return removed;
    }

    private static boolean isWorldTick(final Class<?> type) {
        return net.minecraftforge.event.TickEvent.ServerTickEvent.class.isAssignableFrom(type)
                || net.minecraftforge.event.TickEvent.LevelTickEvent.class.isAssignableFrom(type)
                || net.minecraftforge.event.TickEvent.PlayerTickEvent.class.isAssignableFrom(type)
                || net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent.class.isAssignableFrom(type);
    }

    Held holdWorldTicks() {
        final Map<EventBus<?>, List<EventListener>> held = new IdentityHashMap<>();
        for (final Map.Entry<Class<?>, EventBus<?>> entry : globalBusesByType().entrySet()) {
            if (!isWorldTick(entry.getKey())) {
                continue;
            }
            final EventBus<?> bus = entry.getValue();
            final List<EventListener> added = added(bus);
            if (added.isEmpty()) {
                continue;
            }
            final Set<EventListener> drop = identitySet(added);
            final List<EventListener> main = backingList(bus);
            synchronized (main) {
                main.removeIf(drop::contains);
                monitorList(bus).removeIf(drop::contains);
                call(bus, "invalidateInvoker");
            }
            held.put(bus, added);
        }
        return new Held(held);
    }

    static final class Held {
        private Map<EventBus<?>, List<EventListener>> listeners;

        private Held(final Map<EventBus<?>, List<EventListener>> listeners) {
            this.listeners = listeners;
        }

        boolean isEmpty() {
            return listeners.isEmpty();
        }

        synchronized void release() {
            for (final Map.Entry<EventBus<?>, List<EventListener>> entry : listeners.entrySet()) {
                final EventBus<?> bus = entry.getKey();
                final List<EventListener> main = backingList(bus);
                synchronized (main) {
                    final List<EventListener> monitor = monitorList(bus);
                    for (final EventListener listener : entry.getValue()) {
                        if (listener.priority() == Priority.MONITOR) {
                            monitor.add(listener);
                        } else {
                            main.add(listener);
                        }
                    }
                    call(bus, "invalidateInvoker");
                }
            }
            listeners = Map.of();
        }
    }

    private static boolean isLegacy(final EventListener listener) {
        final Class<?> type = listener.getClass();
        for (final String name : List.of("consumer", "predicate", "booleanBiConsumer")) {
            if (has(type, name) && com.afterburner.loader.legacy.runtime.LegacyEvents.isLegacyListener(call(listener, name))) {
                return true;
            }
        }
        return false;
    }

    private static @org.jspecify.annotations.Nullable Module owner(final EventListener listener) {
        final Class<?> type = listener.getClass();
        for (final String name : List.of("consumer", "predicate", "booleanBiConsumer")) {
            if (has(type, name)) {
                final Object callback = call(listener, name);
                if (callback != null) {
                    return callback.getClass().getModule();
                }
            }
        }
        return null;
    }

    Map<String, EventBus<?>> busesWithAdditions() {
        final Map<String, EventBus<?>> result = new LinkedHashMap<>();
        for (final Map.Entry<Class<?>, EventBus<?>> entry : globalBusesByType().entrySet()) {
            if (hasAdded(entry.getValue())) {
                result.put(entry.getKey().getName(), entry.getValue());
            }
        }
        return result;
    }

    boolean fireForAdded(final List<? extends EventBus<?>> buses, final Runnable fire) {
        if (buses.stream().noneMatch(this::hasAdded)) {
            return false;
        }
        final List<Narrowed> narrowed = new ArrayList<>();
        try {
            for (final EventBus<?> bus : buses) {
                narrowed.add(Narrowed.narrow(bus, added(bus)));
            }
            fire.run();
        } finally {
            for (int i = narrowed.size() - 1; i >= 0; i--) {
                narrowed.get(i).restore();
            }
        }
        return true;
    }

    boolean fireForAdded(final EventBus<?> bus, final Runnable fire) {
        return fireForAdded(List.of(bus), fire);
    }

    @SuppressWarnings("rawtypes")
    record Direct(int priority, java.util.function.@org.jspecify.annotations.Nullable Predicate predicate,
            java.util.function.@org.jspecify.annotations.Nullable Consumer consumer, @org.jspecify.annotations.Nullable ObjBooleanBiConsumer monitor) {}

    @SuppressWarnings("rawtypes")
    static List<Direct> direct(final List<EventListener> listeners) {
        final List<Direct> direct = new ArrayList<>();
        for (final EventListener listener : listeners) {
            final Class<?> type = listener.getClass();
            final Object monitor = has(type, "booleanBiConsumer") ? call(listener, "booleanBiConsumer") : null;
            final Object predicate = monitor == null && has(type, "predicate") ? call(listener, "predicate") : null;
            final Object consumer = monitor == null && predicate == null && has(type, "consumer") ? call(listener, "consumer") : null;
            if (monitor != null || predicate != null || consumer != null) {
                direct.add(new Direct(monitor != null ? Priority.MONITOR : listener.priority(), (java.util.function.Predicate) predicate,
                        (java.util.function.Consumer) consumer, (ObjBooleanBiConsumer) monitor));
            }
        }
        direct.sort((a, b) -> Integer.compare(b.priority(), a.priority()));
        return direct;
    }

    @SuppressWarnings("unchecked")
    static boolean invokeDirectly(final List<Direct> listeners, final Object event) {
        boolean cancelled = false;
        for (final Direct listener : listeners) {
            if (listener.monitor() != null) {
                listener.monitor().accept(event, cancelled);
            } else if (cancelled) {
                continue;
            } else if (listener.predicate() != null) {
                cancelled = listener.predicate().test(event);
            } else if (listener.consumer() != null) {
                listener.consumer().accept(event);
            }
        }
        return cancelled;
    }

    private static boolean has(final Class<?> type, final String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (final Method method : current.getDeclaredMethods()) {
                if (method.getName().equals(name) && method.getParameterCount() == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    static void fireTo(final EventBus<?> bus, final List<EventListener> keep, final Runnable fire) {
        final Narrowed narrowed = Narrowed.narrow(bus, keep);
        try {
            fire.run();
        } finally {
            narrowed.restore();
        }
    }

    static boolean isSelfDestructing(final EventBus<?> bus) {
        final int characteristics = (int) call(bus, "eventCharacteristics");
        return (characteristics & 1) != 0;
    }

    private record Narrowed(EventBus<?> bus, List<EventListener> main, List<EventListener> monitor, boolean wasShutdown) {
        static Narrowed narrow(final EventBus<?> bus, final List<EventListener> keep) {
            final List<EventListener> main = backingList(bus);
            final List<EventListener> monitor = monitorList(bus);
            final AtomicBoolean shutdown = (AtomicBoolean) call(bus, "shutdownFlag");
            synchronized (main) {
                final Set<EventListener> keepSet = identitySet(keep);
                final Narrowed saved = new Narrowed(bus, new ArrayList<>(main), new ArrayList<>(monitor), shutdown.get());
                main.removeIf(listener -> !keepSet.contains(listener));
                monitor.removeIf(listener -> !keepSet.contains(listener));
                if (saved.wasShutdown) {
                    call(bus, "startup");
                } else {
                    call(bus, "invalidateInvoker");
                }
                return saved;
            }
        }

        void restore() {
            final List<EventListener> current = backingList(bus);
            synchronized (current) {
                final AtomicBoolean shutdown = (AtomicBoolean) call(bus, "shutdownFlag");
                if (wasShutdown) {
                    if (!shutdown.get()) {
                        call(bus, "dispose");
                    }
                    return;
                }
                current.clear();
                current.addAll(main);
                final List<EventListener> currentMonitor = monitorList(bus);
                currentMonitor.clear();
                currentMonitor.addAll(monitor);
                call(bus, "invalidateInvoker");
            }
        }
    }

    static List<EventListener> listeners(final EventBus<?> bus) {
        final List<EventListener> main = backingList(bus);
        synchronized (main) {
            final List<EventListener> all = new ArrayList<>(main);
            all.addAll(monitorList(bus));
            return all;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<EventListener> backingList(final EventBus<?> bus) {
        return (List<EventListener>) call(bus, "backingList");
    }

    @SuppressWarnings("unchecked")
    private static List<EventListener> monitorList(final EventBus<?> bus) {
        return (List<EventListener>) call(bus, "monitorBackingList");
    }

    static List<EventBus<?>> globalBuses() {
        return new ArrayList<>(globalBusesByType().values());
    }

    @SuppressWarnings("unchecked")
    private static Map<Class<?>, EventBus<?>> globalBusesByType() {
        final Object buses = call(BusGroup.DEFAULT, "eventBuses");
        return Collections.unmodifiableMap(new LinkedHashMap<>((Map<Class<?>, EventBus<?>>) buses));
    }

    private static final Map<String, Method> METHODS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Object call(final Object target, final String name) {
        final String key = target.getClass().getName() + "#" + name;
        final Method method = METHODS.computeIfAbsent(key, ignored -> find(target.getClass(), name));
        try {
            return method.invoke(target);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Could not call " + key, e);
        }
    }

    private static Method find(final Class<?> type, final String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                final Method method = current.getDeclaredMethod(name);
                UnsafeHacks.setAccessible(method);
                return method;
            } catch (final NoSuchMethodException ignored) {
            }
        }
        for (final Class<?> iface : allInterfaces(type)) {
            try {
                final Method method = iface.getDeclaredMethod(name);
                UnsafeHacks.setAccessible(method);
                return method;
            } catch (final NoSuchMethodException ignored) {
            }
        }
        throw new IllegalStateException("No method " + name + " on " + type.getName()
                + " (this eventbus version is not supported)");
    }

    private static List<Class<?>> allInterfaces(final Class<?> type) {
        final List<Class<?>> result = new ArrayList<>();
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (final Class<?> iface : current.getInterfaces()) {
                collect(iface, result);
            }
        }
        return result;
    }

    private static void collect(final Class<?> iface, final List<Class<?>> result) {
        if (!result.contains(iface)) {
            result.add(iface);
            for (final Class<?> parent : iface.getInterfaces()) {
                collect(parent, result);
            }
        }
    }

    private static Set<EventListener> identitySet(final List<EventListener> listeners) {
        final Set<EventListener> set = Collections.newSetFromMap(new IdentityHashMap<>());
        set.addAll(listeners);
        return set;
    }
}
