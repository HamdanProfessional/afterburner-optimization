package com.afterburner.loader.legacy.runtime;

import java.lang.reflect.Array;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.HashMap;
import java.util.Map;

public final class LegacyTypeResolver {
    private LegacyTypeResolver() {
    }

    public static final class Unknown {
        private Unknown() {
        }
    }

    public static Class<?> resolveRawArgument(final Class<?> targetType, final Class<?> consumerType) {
        final Class<?>[] arguments = resolveRawArguments(targetType, consumerType);
        return arguments.length == 0 ? Unknown.class : arguments[0];
    }

    public static Class<?>[] resolveRawArguments(final Class<?> targetType, final Class<?> consumerType) {
        final Type[] found = findArguments(consumerType, targetType, Map.of());
        if (found == null) {
            return new Class<?>[0];
        }
        final Class<?>[] out = new Class<?>[found.length];
        for (int i = 0; i < found.length; i++) {
            final Class<?> raw = rawClass(found[i]);
            out[i] = raw == null ? Unknown.class : raw;
        }
        return out;
    }

    private static Type[] findArguments(final Type current, final Class<?> target, final Map<TypeVariable<?>, Type> bindings) {
        final Type resolved = substitute(current, bindings);
        final Class<?> raw = rawClass(resolved);
        if (raw == null) {
            return null;
        }
        if (raw.equals(target)) {
            if (resolved instanceof ParameterizedType parameterized) {
                final Type[] arguments = parameterized.getActualTypeArguments();
                final Type[] out = new Type[arguments.length];
                for (int i = 0; i < arguments.length; i++) {
                    out[i] = substitute(arguments[i], bindings);
                }
                return out;
            }
            return new Type[0];
        }
        final Map<TypeVariable<?>, Type> inner = new HashMap<>(bindings);
        if (resolved instanceof ParameterizedType parameterized) {
            final TypeVariable<?>[] variables = raw.getTypeParameters();
            final Type[] arguments = parameterized.getActualTypeArguments();
            for (int i = 0; i < variables.length && i < arguments.length; i++) {
                final Type value = substitute(arguments[i], bindings);
                if (!value.equals(variables[i])) {
                    inner.put(variables[i], value);
                }
            }
        }
        for (final Type itf : raw.getGenericInterfaces()) {
            final Type[] found = findArguments(itf, target, inner);
            if (found != null) {
                return found;
            }
        }
        final Type parent = raw.getGenericSuperclass();
        return parent == null ? null : findArguments(parent, target, inner);
    }

    private static Type substitute(final Type type, final Map<TypeVariable<?>, Type> bindings) {
        if (type instanceof TypeVariable<?> variable) {
            final Type bound = bindings.get(variable);
            return bound == null || bound.equals(variable) ? variable : substitute(bound, bindings);
        }
        return type;
    }

    private static Class<?> rawClass(final Type type) {
        if (type instanceof Class<?> cls) {
            return cls;
        }
        if (type instanceof ParameterizedType parameterized) {
            return rawClass(parameterized.getRawType());
        }
        if (type instanceof GenericArrayType array) {
            final Class<?> component = rawClass(array.getGenericComponentType());
            return component == null ? null : Array.newInstance(component, 0).getClass();
        }
        if (type instanceof WildcardType wildcard && wildcard.getUpperBounds().length == 1) {
            return rawClass(wildcard.getUpperBounds()[0]);
        }
        return null;
    }
}
