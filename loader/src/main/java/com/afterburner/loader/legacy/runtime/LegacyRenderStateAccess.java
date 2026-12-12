package com.afterburner.loader.legacy.runtime;

public interface LegacyRenderStateAccess {
    Object afterburner$source();

    float afterburner$partialTick();

    void afterburner$capture(Object source, float partialTick);
}
