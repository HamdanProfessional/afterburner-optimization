package com.afterburner.loader.legacy.runtime;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;

@FunctionalInterface
public interface LegacyReloadListener extends PreparableReloadListener {
    CompletableFuture<Void> reload(PreparableReloadListener.PreparationBarrier barrier, ResourceManager manager,
            ProfilerFiller prepareProfiler, ProfilerFiller applyProfiler, Executor prepareExecutor, Executor applyExecutor);

    @Override
    default CompletableFuture<Void> reload(final PreparableReloadListener.SharedState state, final Executor prepareExecutor,
            final PreparableReloadListener.PreparationBarrier barrier, final Executor applyExecutor) {
        final AtomicBoolean waited = new AtomicBoolean();
        final PreparableReloadListener.PreparationBarrier tracking = new PreparableReloadListener.PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(final T value) {
                waited.set(true);
                return barrier.wait(value);
            }
        };
        final CompletableFuture<Void> future;
        try {
            future = reload(tracking, state.resourceManager(), InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE,
                    prepareExecutor, applyExecutor);
        } catch (final RuntimeException | LinkageError e) {
            return Guard.skip(this, e, waited, barrier);
        }
        return future.exceptionallyCompose(e -> Guard.skip(this, e, waited, barrier));
    }

    final class Guard {
        private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

        private Guard() {
        }

        static CompletableFuture<Void> skip(final Object listener, final Throwable error, final AtomicBoolean waited,
                final PreparableReloadListener.PreparationBarrier barrier) {
            LinkageError gap = null;
            Throwable at = error;
            for (int depth = 0; at != null && depth < 16; depth++, at = at.getCause()) {
                if (at instanceof LinkageError linkage) {
                    final boolean initializer = linkage instanceof ExceptionInInitializerError;
                    if (!initializer || linkage.getCause() == null || linkage.getCause() instanceof LinkageError) {
                        gap = linkage;
                    }
                    break;
                }
            }
            if (gap == null) {
                return CompletableFuture.failedFuture(error);
            }
            final String what = listener.getClass().getName().replaceAll("\\$\\$Lambda.*", " (lambda)");
            if (TOLD.add(what)) {
                LegacyNotices.reloadListener(what, LegacyNotices.reason(gap));
            }
            return waited.get() ? CompletableFuture.completedFuture(null) : barrier.wait(null).thenApply(ignored -> null);
        }
    }
}
