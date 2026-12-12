package com.afterburner.loader.forge;

public final class LegacyFieldAccess {
    private LegacyFieldAccess() {
    }

    public static void set(final Object instance, final Class<?> owner, final String name, final Object value) {
        Access.set(instance, owner, name, value);
    }

    public static java.lang.reflect.Method method(final Class<?> owner, final String name, final Class<?>... parameters) {
        return Access.method(owner, name, parameters);
    }

    public static <T> java.lang.reflect.Constructor<T> constructor(final Class<T> owner, final Class<?>... parameters) {
        return Access.constructor(owner, parameters);
    }

    public static <T> T construct(final java.lang.reflect.Constructor<T> constructor, final Object... arguments) {
        return Access.construct(constructor, arguments);
    }

    public static <T> T allocate(final Class<T> type) {
        return Access.allocate(type);
    }
}
