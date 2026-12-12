package com.afterburner.loader.forge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraftforge.unsafe.UnsafeHacks;

final class Access {
    private static final sun.misc.Unsafe UNSAFE = unsafe();

    private Access() {}

    static Field field(final Class<?> owner, final String name) {
        try {
            final Field field = owner.getDeclaredField(name);
            UnsafeHacks.setAccessible(field);
            return field;
        } catch (final NoSuchFieldException e) {
            throw new IllegalStateException("Missing field " + owner.getName() + "." + name
                    + " (this Forge version is not supported)", e);
        }
    }

    static Method method(final Class<?> owner, final String name, final Class<?>... parameters) {
        try {
            final Method method = owner.getDeclaredMethod(name, parameters);
            UnsafeHacks.setAccessible(method);
            return method;
        } catch (final NoSuchMethodException e) {
            throw new IllegalStateException("Missing method " + owner.getName() + "." + name
                    + " (this Forge version is not supported)", e);
        }
    }

    static <T> Constructor<T> constructor(final Class<T> owner, final Class<?>... parameters) {
        try {
            final Constructor<T> constructor = owner.getDeclaredConstructor(parameters);
            UnsafeHacks.setAccessible(constructor);
            return constructor;
        } catch (final NoSuchMethodException e) {
            throw new IllegalStateException("Missing constructor of " + owner.getName()
                    + " (this Forge version is not supported)", e);
        }
    }

    @SuppressWarnings("unchecked")
    static <T> T get(final Field field, final Object instance) {
        try {
            return (T) field.get(instance);
        } catch (final IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    static <T> T get(final Object instance, final Class<?> owner, final String name) {
        return (T) get(field(owner, name), instance);
    }

    static boolean getBoolean(final Field field, final Object instance) {
        try {
            return field.getBoolean(instance);
        } catch (final IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static void setBoolean(final Field field, final Object instance, final boolean value) {
        if (Modifier.isStatic(field.getModifiers())) {
            UNSAFE.putBooleanVolatile(UNSAFE.staticFieldBase(field), UNSAFE.staticFieldOffset(field), value);
        } else {
            UNSAFE.putBooleanVolatile(instance, UNSAFE.objectFieldOffset(field), value);
        }
    }

    static void set(final Field field, final Object instance, final Object value) {
        final boolean isStatic = Modifier.isStatic(field.getModifiers());
        final Object base = isStatic ? UNSAFE.staticFieldBase(field) : instance;
        final long offset = isStatic ? UNSAFE.staticFieldOffset(field) : UNSAFE.objectFieldOffset(field);
        final Class<?> type = field.getType();
        if (!type.isPrimitive()) {
            UNSAFE.putObjectVolatile(base, offset, value);
        } else if (type == int.class) {
            UNSAFE.putIntVolatile(base, offset, (Integer) value);
        } else if (type == boolean.class) {
            UNSAFE.putBooleanVolatile(base, offset, (Boolean) value);
        } else if (type == long.class) {
            UNSAFE.putLongVolatile(base, offset, (Long) value);
        } else if (type == float.class) {
            UNSAFE.putFloatVolatile(base, offset, (Float) value);
        } else if (type == double.class) {
            UNSAFE.putDoubleVolatile(base, offset, (Double) value);
        } else if (type == byte.class) {
            UNSAFE.putByteVolatile(base, offset, (Byte) value);
        } else if (type == short.class) {
            UNSAFE.putShortVolatile(base, offset, (Short) value);
        } else {
            UNSAFE.putCharVolatile(base, offset, (Character) value);
        }
    }

    static void set(final Object instance, final Class<?> owner, final String name, final Object value) {
        set(field(owner, name), instance, value);
    }

    static void open(final java.lang.reflect.AccessibleObject member) {
        UnsafeHacks.setAccessible(member);
    }

    static java.lang.invoke.MethodHandle staticFinalSetter(final Field field) {
        final Object base = UNSAFE.staticFieldBase(field);
        final long offset = UNSAFE.staticFieldOffset(field);
        final Class<?> type = field.getType();
        final String name = !type.isPrimitive() ? "putObjectVolatile"
                : "put" + Character.toUpperCase(type.getName().charAt(0)) + type.getName().substring(1) + "Volatile";
        final Class<?> valueType = type.isPrimitive() ? type : Object.class;
        try {
            final java.lang.invoke.MethodHandle put = java.lang.invoke.MethodHandles.publicLookup().findVirtual(sun.misc.Unsafe.class, name,
                    java.lang.invoke.MethodType.methodType(void.class, Object.class, long.class, valueType));
            return java.lang.invoke.MethodHandles.insertArguments(put, 0, UNSAFE, base, offset)
                    .asType(java.lang.invoke.MethodType.methodType(void.class, type));
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Can't write " + field, e);
        }
    }

    @SuppressWarnings("unchecked")
    static <T> T invoke(final Method method, final Object instance, final Object... arguments) {
        try {
            return (T) method.invoke(instance, arguments);
        } catch (final InvocationTargetException e) {
            throw rethrow(e.getCause() == null ? e : e.getCause());
        } catch (final IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static <T> T construct(final Constructor<T> constructor, final Object... arguments) {
        try {
            return constructor.newInstance(arguments);
        } catch (final InvocationTargetException e) {
            throw rethrow(e.getCause() == null ? e : e.getCause());
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static RuntimeException rethrow(final Throwable throwable) {
        Access.<RuntimeException>sneak(throwable);
        return new IllegalStateException(throwable);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void sneak(final Throwable throwable) throws E {
        throw (E) throwable;
    }

    private static sun.misc.Unsafe unsafe() {
        try {
            final Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (sun.misc.Unsafe) field.get(null);
        } catch (final ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static <T> T allocate(final Class<T> type) {
        try {
            return type.cast(UNSAFE.allocateInstance(type));
        } catch (final InstantiationException e) {
            throw rethrow(e);
        }
    }
}
