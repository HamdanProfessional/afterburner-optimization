package com.afterburner.loader.forge;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;

public final class LiveDataErrors {
    private static final Map<ResourceKey<?>, Exception> ERRORS = new ConcurrentHashMap<>();
    private static volatile boolean listening;

    private LiveDataErrors() {
    }

    public static void record(final Map<ResourceKey<?>, Exception> errors) {
        if (listening && errors != null) {
            errors.forEach((key, error) -> {
                if (key != null && error != null) {
                    ERRORS.put(key, error);
                }
            });
        }
    }

    static void listen() {
        ERRORS.clear();
        listening = true;
    }

    static Map<ResourceKey<?>, Exception> stop() {
        listening = false;
        final Map<ResourceKey<?>, Exception> errors = new TreeMap<>((a, b) -> {
            final int registry = a.registry().compareTo(b.registry());
            return registry != 0 ? registry : a.identifier().compareTo(b.identifier());
        });
        errors.putAll(ERRORS);
        ERRORS.clear();
        return errors;
    }
}
