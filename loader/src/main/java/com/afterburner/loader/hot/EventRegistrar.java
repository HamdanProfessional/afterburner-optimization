package com.afterburner.loader.hot;

import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;
import net.minecraftforge.eventbus.api.listener.EventListener;
import net.minecraftforge.eventbus.api.listener.ObjBooleanBiConsumer;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.eventbus.internal.Event;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class EventRegistrar {
    record Registered(EventBus<?> bus, EventListener listener) {}

    private EventRegistrar() {}

    static List<Registered> register(final Object target) {
        final boolean staticOnly = target instanceof Class<?>;
        final Class<?> type = staticOnly ? (Class<?>) target : target.getClass();
        final List<Registered> added = new ArrayList<>();
        try {
            for (final Method method : type.getDeclaredMethods()) {
                final SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
                if (annotation == null) {
                    continue;
                }
                final boolean isStatic = Modifier.isStatic(method.getModifiers());
                if (staticOnly && !isStatic) {
                    throw fail(method, "is not static, so register an instance instead of the class");
                }
                added.add(add(method, isStatic ? null : target, annotation));
            }
        } catch (final RuntimeException e) {
            unregister(added);
            throw e;
        }
        if (added.isEmpty()) {
            throw new IllegalArgumentException(type.getName() + " has no @SubscribeEvent methods");
        }
        return added;
    }

    static void unregister(final List<Registered> registered) {
        for (final Registered entry : registered) {
            entry.bus().removeListener(entry.listener());
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Registered add(final Method method, final Object instance, final SubscribeEvent annotation) {
        final Class<?>[] params = method.getParameterTypes();
        if (params.length < 1 || params.length > 2 || !Event.class.isAssignableFrom(params[0])) {
            throw fail(method, "must take the event as its first parameter");
        }
        final Class<? extends Event> eventType = (Class<? extends Event>) params[0];
        final boolean cancellable = Cancellable.class.isAssignableFrom(eventType);
        final byte priority = annotation.priority();
        final Class<?> returns = method.getReturnType();
        method.setAccessible(true);

        if (!cancellable) {
            if (params.length != 1 || returns != void.class || annotation.alwaysCancelling()) {
                throw fail(method, "listens to a non-cancellable event, so it must be void m(Event)");
            }
            final EventBus bus = EventBus.create(BusGroup.DEFAULT, (Class) eventType);
            return new Registered(bus, bus.addListener(priority, (Consumer) event -> invoke(method, instance, event)));
        }

        final CancellableEventBus bus = CancellableEventBus.create(BusGroup.DEFAULT, (Class) eventType);
        if (params.length == 2) {
            if (params[1] != boolean.class || returns != void.class || priority != Priority.MONITOR) {
                throw fail(method, "is a cancellation-aware monitor, so it must be "
                        + "void m(Event, boolean) with priority MONITOR");
            }
            return new Registered(bus, bus.addListener((ObjBooleanBiConsumer) (event, cancelled) ->
                    invoke(method, instance, event, cancelled)));
        }
        if (returns == boolean.class) {
            if (annotation.alwaysCancelling() || priority == Priority.MONITOR) {
                throw fail(method, "returns boolean, which can't be combined with alwaysCancelling or MONITOR");
            }
            return new Registered(bus, bus.addListener(priority, (Predicate) event ->
                    (Boolean) invoke(method, instance, event)));
        }
        if (returns != void.class) {
            throw fail(method, "must return void or boolean");
        }
        if (annotation.alwaysCancelling() && priority == Priority.MONITOR) {
            throw fail(method, "is a MONITOR listener, which can't cancel");
        }
        final Consumer consumer = event -> invoke(method, instance, event);
        return new Registered(bus, annotation.alwaysCancelling() ? bus.addListener(priority, true, consumer)
                : bus.addListener(priority, consumer));
    }

    private static Object invoke(final Method method, final Object instance, final Object... args) {
        try {
            return method.invoke(instance, args);
        } catch (final InvocationTargetException e) {
            final Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new RuntimeException(cause);
        } catch (final IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static IllegalArgumentException fail(final Method method, final String problem) {
        return new IllegalArgumentException("@SubscribeEvent method " + method.getDeclaringClass().getName() + "."
                + method.getName() + " " + problem);
    }
}
