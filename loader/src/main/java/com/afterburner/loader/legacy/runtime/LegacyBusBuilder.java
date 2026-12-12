package com.afterburner.loader.legacy.runtime;

public final class LegacyBusBuilder {
    private LegacyBusBuilder() {
    }

    public static LegacyBusBuilder builder() {
        return new LegacyBusBuilder();
    }

    public LegacyBusBuilder setTrackPhases(final boolean track) {
        return this;
    }

    public LegacyBusBuilder startShutdown() {
        return this;
    }

    public LegacyBusBuilder checkTypesOnDispatch() {
        return this;
    }

    public LegacyBusBuilder useModLauncher() {
        return this;
    }

    public LegacyBusBuilder markerType(final Class<?> type) {
        return this;
    }

    public LegacyBusBuilder allowPerPhasePost() {
        return this;
    }

    public LegacyEventBus build() {
        return LegacyEvents.newBus();
    }
}
