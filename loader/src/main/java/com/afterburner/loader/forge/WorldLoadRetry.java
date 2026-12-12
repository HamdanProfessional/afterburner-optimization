package com.afterburner.loader.forge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.repository.PackRepository;

public final class WorldLoadRetry {
    private static final int ROUNDS = 8;
    private static final Map<ResourceKey<?>, Exception> ERRORS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> INNER = ThreadLocal.withInitial(() -> false);

    private WorldLoadRetry() {
    }

    public static boolean wanted() {
        return !INNER.get() && LivePacks.any();
    }

    public static void record(final Map<ResourceKey<?>, Exception> errors) {
        if (errors != null) {
            errors.forEach((key, error) -> {
                if (key != null && error != null) {
                    ERRORS.put(key, error);
                }
            });
        }
    }

    public static <R> CompletableFuture<R> load(final PackRepository repository, final Supplier<CompletableFuture<R>> attempt) {
        return round(repository, attempt, 0, new LinkedHashMap<>());
    }

    private static <R> CompletableFuture<R> round(final PackRepository repository, final Supplier<CompletableFuture<R>> attempt,
            final int round, final Map<String, String> leftOut) {
        ERRORS.clear();
        CompletableFuture<R> future;
        INNER.set(true);
        try {
            future = attempt.get();
        } catch (final RuntimeException e) {
            future = CompletableFuture.failedFuture(e);
        } finally {
            INNER.set(false);
        }
        return future.handle((result, error) -> {
            if (error == null) {
                report(leftOut);
                return CompletableFuture.completedFuture(result);
            }
            final Map<ResourceKey<?>, Exception> failed = Map.copyOf(ERRORS);
            ERRORS.clear();
            if (failed.isEmpty() || round + 1 >= ROUNDS || !hide(repository, failed, leftOut)) {
                report(leftOut);
                return CompletableFuture.<R>failedFuture(error instanceof CompletionException && error.getCause() != null ? error.getCause() : error);
            }
            LiveForgeMods.LOGGER.info("Loading the world data again without {} live mod data entries the game can't read", leftOut.size());
            return round(repository, attempt, round + 1, leftOut);
        }).thenCompose(next -> next);
    }

    private static boolean hide(final PackRepository repository, final Map<ResourceKey<?>, Exception> failed, final Map<String, String> leftOut) {
        final List<String> packs = new ArrayList<>(repository.getSelectedIds());
        boolean hid = false;
        for (final Map.Entry<ResourceKey<?>, Exception> entry : failed.entrySet()) {
            try {
                if (LivePacks.hide(repository, packs, entry.getKey()) != null) {
                    hid = true;
                    leftOut.put(entry.getKey().registry().getPath() + " " + entry.getKey().identifier(), LiveModLoad.rootMessage(entry.getValue()));
                }
                for (final String referrer : LivePacks.hideReferrers(repository, packs, entry.getKey(), entry.getValue())) {
                    hid = true;
                    leftOut.put(referrer, "refers to " + entry.getKey().identifier().getPath() + " entries left out");
                }
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.warn("Could not leave out the data entry {}", entry.getKey(), e);
            }
        }
        return hid;
    }

    private static void report(final Map<String, String> leftOut) {
        leftOut.forEach((entry, why) -> LiveForgeMods.LOGGER.warn("Left out data pack entry {} ({})", entry, why));
        leftOut.clear();
    }
}
