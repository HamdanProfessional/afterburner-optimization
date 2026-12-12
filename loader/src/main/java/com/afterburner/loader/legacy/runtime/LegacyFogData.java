package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.renderer.fog.FogRenderer;

public class LegacyFogData {
    public final FogRenderer.FogMode mode;
    public float start;
    public float end;
    public LegacyFogShape shape;

    public LegacyFogData(final FogRenderer.FogMode mode) {
        this.mode = mode;
    }
}
