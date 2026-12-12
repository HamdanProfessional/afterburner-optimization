package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LegacyAfterListener {
    private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner/Legacy");
    private static final ThreadLocal<Frame> FRAME = ThreadLocal.withInitial(Frame::new);

    private LegacyAfterListener() {
    }

    public static void add(final Runnable task) {
        final Frame frame = FRAME.get();
        if (frame.depth > 0) {
            frame.tasks.add(task);
        }
    }

    static int enter() {
        final Frame frame = FRAME.get();
        frame.depth++;
        return frame.tasks.size();
    }

    static void exit(final int mark) {
        final Frame frame = FRAME.get();
        frame.depth--;
        final List<Runnable> tasks = frame.tasks;
        if (tasks.size() <= mark) {
            return;
        }
        final Runnable[] pending = tasks.subList(mark, tasks.size()).toArray(new Runnable[0]);
        tasks.subList(mark, tasks.size()).clear();
        for (final Runnable task : pending) {
            try {
                task.run();
            } catch (final RuntimeException | LinkageError e) {
                LOGGER.warn("Finishing a 1.21 listener's drawing failed: {}", e.toString());
            }
        }
    }

    private static final class Frame {
        private int depth;
        private final List<Runnable> tasks = new ArrayList<>();
    }
}
