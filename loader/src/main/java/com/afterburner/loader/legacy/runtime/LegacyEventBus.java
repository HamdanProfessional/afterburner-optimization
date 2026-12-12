package com.afterburner.loader.legacy.runtime;

import java.util.function.Consumer;

import net.minecraftforge.eventbus.api.bus.BusGroup;

public interface LegacyEventBus {
    void register(Object target);

    void unregister(Object target);

    <T> void addListener(LegacyEventPriority priority, boolean receiveCanceled, Class<T> type, Consumer<T> listener);

    <T> void addGenericListener(Class<?> generic, LegacyEventPriority priority, boolean receiveCanceled, Class<T> type, Consumer<T> listener);

    boolean post(Object event);

    default <T> T fire(final T event) {
        post(event);
        return event;
    }

    default void start() {
    }

    default void shutdown() {
    }

    BusGroup group();

    default <T> void addListener(final Consumer<T> listener) {
        LegacyEvents.addListener(this, listener);
    }

    default <T> void addListener(final LegacyEventPriority priority, final Consumer<T> listener) {
        LegacyEvents.addListener(this, priority, listener);
    }

    default <T> void addListener(final LegacyEventPriority priority, final boolean receiveCanceled, final Consumer<T> listener) {
        LegacyEvents.addListener(this, priority, receiveCanceled, listener);
    }
}
