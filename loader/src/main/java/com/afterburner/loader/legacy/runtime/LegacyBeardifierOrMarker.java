package com.afterburner.loader.legacy.runtime;

public interface LegacyBeardifierOrMarker extends LegacyDensityFunctionSimpleFunction {
    @Override
    default double compute(final LegacyDensityFunctionContext context) {
        return 0.0;
    }

    @Override
    default double minValue() {
        return 0.0;
    }

    @Override
    default double maxValue() {
        return 0.0;
    }
}
