package com.afterburner.loader.service;

import com.afterburner.loader.api.Scheduler;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

public final class SchedulerImpl implements Scheduler {
    private static final List<SchedulerImpl> SERVER = new CopyOnWriteArrayList<>();
    private static final List<SchedulerImpl> CLIENT = new CopyOnWriteArrayList<>();

    private final String owner;
    private final Logger logger;
    private final ConcurrentLinkedQueue<TaskImpl> pending = new ConcurrentLinkedQueue<>();
    private final List<TaskImpl> tasks = new CopyOnWriteArrayList<>();
    private volatile boolean disposed;
    private volatile Thread mainThread;

    public SchedulerImpl(final String owner, final Logger logger, final boolean serverSide) {
        this.owner = owner;
        this.logger = logger;
        (serverSide ? SERVER : CLIENT).add(this);
    }

    public static void tickAll(final boolean serverSide) {
        for (final SchedulerImpl scheduler : serverSide ? SERVER : CLIENT) {
            scheduler.tick();
        }
    }

    private void tick() {
        if (disposed) {
            return;
        }
        mainThread = Thread.currentThread();
        TaskImpl added;
        while ((added = pending.poll()) != null) {
            tasks.add(added);
        }
        if (tasks.isEmpty()) {
            return;
        }
        final List<TaskImpl> due = new ArrayList<>();
        tasks.removeIf(task -> {
            if (task.cancelled) {
                return true;
            }
            if (--task.remaining > 0) {
                return false;
            }
            due.add(task);
            if (task.period > 0) {
                task.remaining = task.period;
                return false;
            }
            return true;
        });
        for (final TaskImpl task : due) {
            if (disposed) {
                return;
            }
            if (task.cancelled) {
                continue;
            }
            try {
                task.runnable.run();
            } catch (final Throwable t) {
                logger.error("Scheduled task of hot mod {} failed{}", owner,
                        task.period > 0 ? "; the repeating task was cancelled" : "", t);
                task.cancelled = true;
            }
        }
    }

    private TaskImpl schedule(final int delay, final int period, final Runnable runnable) {
        Objects.requireNonNull(runnable, "task");
        if (disposed) {
            throw new IllegalStateException("Hot mod " + owner + " has been unloaded");
        }
        final TaskImpl task = new TaskImpl(runnable, Math.max(1, delay), Math.max(0, period));
        pending.add(task);
        return task;
    }

    @Override
    public Task runLater(final int delayTicks, final Runnable task) {
        return schedule(delayTicks, 0, task);
    }

    @Override
    public Task runRepeating(final int delayTicks, final int periodTicks, final Runnable task) {
        if (periodTicks < 1) {
            throw new IllegalArgumentException("periodTicks must be at least 1");
        }
        return schedule(delayTicks, periodTicks, task);
    }

    @Override
    public void runOnMainThread(final Runnable task) {
        if (Thread.currentThread() == mainThread && !disposed) {
            try {
                task.run();
            } catch (final Throwable t) {
                logger.error("Main thread task of hot mod {} failed", owner, t);
            }
            return;
        }
        schedule(1, 0, task);
    }

    @Override
    public void cancelAll() {
        pending.forEach(task -> task.cancelled = true);
        pending.clear();
        tasks.forEach(task -> task.cancelled = true);
    }

    public void dispose() {
        disposed = true;
        cancelAll();
        SERVER.remove(this);
        CLIENT.remove(this);
    }

    private static final class TaskImpl implements Task {
        private final Runnable runnable;
        private final int period;
        private int remaining;
        private volatile boolean cancelled;

        private TaskImpl(final Runnable runnable, final int delay, final int period) {
            this.runnable = runnable;
            this.remaining = delay;
            this.period = period;
        }

        @Override
        public void cancel() {
            cancelled = true;
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }
    }
}
