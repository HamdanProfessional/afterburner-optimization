package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;

public class LegacyTesselator {
    public static void init() {
    }

    public static LegacyTesselator getInstance() {
        return new LegacyTesselator();
    }

    public LegacyTesselator(final int bufferSize) {
    }

    public LegacyTesselator() {
    }

    public BufferBuilder begin(final PrimitiveTopology mode, final VertexFormat format) {
        return null;
    }

    public void clear() {
    }
}
