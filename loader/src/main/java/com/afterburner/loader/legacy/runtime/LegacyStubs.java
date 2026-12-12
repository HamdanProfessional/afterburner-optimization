package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

public final class LegacyStubs {
    private LegacyStubs() {
    }

    public static Predicate<Object> truePredicate() {
        return value -> true;
    }

    public static BiPredicate<Object, Object> trueBiPredicate() {
        return (first, second) -> true;
    }

    public static Consumer<Object> doNothingConsumer() {
        return value -> {
        };
    }

    public static BiConsumer<Object, Object> doNothingBiConsumer() {
        return (first, second) -> {
        };
    }

    public static Runnable doNothingRunnable() {
        return () -> {
        };
    }

    public static Function<Object, Object> identityFunction() {
        return value -> value;
    }

    public static UnaryOperator<Object> identityUnaryOperator() {
        return value -> value;
    }

    public static Supplier<Object> nullSupplier() {
        return () -> null;
    }

    public static BooleanSupplier falseBooleanSupplier() {
        return () -> false;
    }

    public static Optional<Object> emptyOptional() {
        return Optional.empty();
    }

    public static String emptyString() {
        return "";
    }

    public static List<Object> newList() {
        return new ArrayList<>();
    }

    public static Collection<Object> newCollection() {
        return new ArrayList<>();
    }

    public static Iterable<Object> newIterable() {
        return new ArrayList<>();
    }

    public static Set<Object> newSet() {
        return new HashSet<>();
    }

    public static Map<Object, Object> newMap() {
        return new HashMap<>();
    }

    public static Object nullValue() {
        return null;
    }
}
