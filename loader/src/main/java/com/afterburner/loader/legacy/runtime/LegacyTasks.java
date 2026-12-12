package com.afterburner.loader.legacy.runtime;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraftforge.fml.event.lifecycle.ParallelDispatchEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;

public final class LegacyTasks {
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

    private LegacyTasks() {
    }

    public static void execute(final BlockableEventLoop<?> loop, final Runnable task) {
        loop.execute(guard(task));
    }

    public static void executeIfPossible(final BlockableEventLoop<?> loop, final Runnable task) {
        loop.executeIfPossible(guard(task));
    }

    public static void executeBlocking(final BlockableEventLoop<?> loop, final Runnable task) {
        loop.executeBlocking(guard(task));
    }

    public static CompletableFuture<Void> submit(final BlockableEventLoop<?> loop, final Runnable task) {
        return loop.submit(guard(task));
    }

    public static CompletableFuture<Void> enqueueWork(final CustomPayloadEvent.Context context, final Runnable task) {
        return context.enqueueWork(guard(task));
    }

    public static CompletableFuture<Void> enqueueSetupWork(final ParallelDispatchEvent event, final Runnable task) {
        return event.enqueueWork(guard(task));
    }

    public static <T> CompletableFuture<T> enqueueSetupWork(final ParallelDispatchEvent event, final Supplier<T> task) {
        return event.enqueueWork(guard(task));
    }

    static Runnable guard(final Runnable task) {
        if (task == null) {
            return null;
        }
        return () -> {
            try {
                task.run();
            } catch (final LinkageError | RuntimeException e) {
                if (!skip(task, e)) {
                    throw e;
                }
            }
        };
    }

    static <T> Supplier<T> guard(final Supplier<T> task) {
        if (task == null) {
            return null;
        }
        return () -> {
            try {
                return task.get();
            } catch (final LinkageError | RuntimeException e) {
                if (!skip(task, e)) {
                    throw e;
                }
                return null;
            }
        };
    }

    private static boolean skip(final Object task, final Throwable error) {
        Throwable gap = null;
        if (error instanceof LinkageError linkage) {
            gap = LegacyListenerGuard.gap(linkage) ? linkage : null;
        } else if (error instanceof RuntimeException runtime) {
            gap = LegacyListenerGuard.wrappedGap(runtime);
            if (gap == null && LegacyHooks.leftOutEntry(runtime)) {
                gap = runtime;
            }
        }
        if (gap == null) {
            return false;
        }
        skipped(task, gap);
        return true;
    }

    private static void skipped(final Object task, final Throwable error) {
        String what = task.getClass().getName();
        final int lambda = what.indexOf("$$Lambda");
        if (lambda > 0) {
            what = what.substring(0, lambda);
        }
        final String modId = task.getClass().getModule().getName();
        if (TOLD.add(what)) {
            LegacyNotices.task(modId, what, LegacyNotices.reason(error));
        } else {
            LegacyEvents.LOGGER.debug("1.21 task {} skipped again: {}", what, error.toString());
        }
    }
}
