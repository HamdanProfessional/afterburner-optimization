package com.afterburner.loader.service;

import com.afterburner.loader.api.hud.HudLayer;
import com.afterburner.loader.api.hud.VanillaHud;

public interface HudBridge {
    HudBridge NOOP = new HudBridge() {};

    default boolean available() {
        return false;
    }

    default void addLayer(final String owner, final String name, final HudLayer layer) {}

    default void removeLayer(final String owner, final String name) {}

    default void removeOwner(final String owner) {}

    default void setHidden(final String owner, final VanillaHud element, final boolean hidden) {}

    default void toast(final String title, final String description) {}

    default void actionBar(final String message) {}

    static HudBridge current() {
        return Holder.bridge;
    }

    static void install(final HudBridge bridge) {
        Holder.bridge = bridge == null ? NOOP : bridge;
    }

    final class Holder {
        private static volatile HudBridge bridge = NOOP;

        private Holder() {}
    }
}
