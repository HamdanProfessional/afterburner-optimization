package com.afterburner.loader.legacy.runtime;

import net.minecraftforge.eventbus.api.listener.Priority;

public enum LegacyEventPriority {
    HIGHEST(Priority.HIGHEST), HIGH(Priority.HIGH), NORMAL(Priority.NORMAL), LOW(Priority.LOW), LOWEST(Priority.LOWEST),
    MONITOR(Priority.MONITOR);

    private final byte priority;

    LegacyEventPriority(final byte priority) {
        this.priority = priority;
    }

    public byte priority() {
        return priority;
    }
}
