package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

public final class LegacyAccess {
    public static final int GET = 0;
    public static final int PUT = 1;
    public static final int GET_STATIC = 2;
    public static final int PUT_STATIC = 3;
    public static final int VIRTUAL = 4;
    public static final int STATIC = 5;

    private LegacyAccess() {
    }

    public static CallSite bootstrap(final MethodHandles.Lookup caller, final String name, final MethodType type, final int kind,
            final String owner) {
        MethodHandle target;
        try {
            final Class<?> declaring = Class.forName(owner.replace('/', '.'), false, caller.lookupClass().getClassLoader());
            final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(declaring, MethodHandles.lookup());
            target = switch (kind) {
                case GET -> lookup.findGetter(declaring, name, type.returnType());
                case PUT -> setter(lookup, declaring, name, type.parameterType(1), false);
                case GET_STATIC -> lookup.findStaticGetter(declaring, name, type.returnType());
                case PUT_STATIC -> setter(lookup, declaring, name, type.parameterType(0), true);
                case VIRTUAL -> lookup.findVirtual(declaring, name, type.dropParameterTypes(0, 1));
                case STATIC -> lookup.findStatic(declaring, name, type);
                default -> throw new IllegalArgumentException("access kind " + kind);
            };
            target = target.asType(type);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            final IllegalAccessError error = new IllegalAccessError(owner.replace('/', '.') + "." + name + " can't be reached: " + e);
            target = MethodHandles.dropArguments(
                    MethodHandles.throwException(type.returnType(), IllegalAccessError.class).bindTo(error), 0, type.parameterList());
        }
        return new ConstantCallSite(target);
    }

    private static MethodHandle setter(final MethodHandles.Lookup lookup, final Class<?> declaring, final String name, final Class<?> type,
            final boolean isStatic) throws ReflectiveOperationException {
        try {
            return isStatic ? lookup.findStaticSetter(declaring, name, type) : lookup.findSetter(declaring, name, type);
        } catch (final IllegalAccessException finalField) {
            final Field field = declaring.getDeclaredField(name);
            if (Modifier.isStatic(field.getModifiers()) != isStatic || field.getType() != type) {
                throw finalField;
            }
            field.setAccessible(true);
            return lookup.unreflectSetter(field);
        }
    }
}
