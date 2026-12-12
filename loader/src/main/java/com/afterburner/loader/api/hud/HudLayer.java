package com.afterburner.loader.api.hud;

@FunctionalInterface
public interface HudLayer {
    void render(HudCanvas canvas, float partialTick);
}
