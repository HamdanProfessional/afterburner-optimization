package com.afterburner.loader.legacy.runtime;

import net.minecraftforge.client.event.ViewportEvent;

public final class LegacyFogHooks {
    private LegacyFogHooks() {
    }

    public static LegacyFogShape getShaderFogShape() {
        return LegacyFogShape.SPHERE;
    }

    public static void setShaderFogShape(final LegacyFogShape shape) {
    }

    public static LegacyFogShape getFogShape(final ViewportEvent.RenderFog event) {
        return LegacyFogShape.SPHERE;
    }

    public static void setFogShape(final ViewportEvent.RenderFog event, final LegacyFogShape shape) {
    }
}
