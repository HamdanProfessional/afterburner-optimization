package com.afterburner.loader.service;

import com.afterburner.loader.api.hud.HudApi;
import com.afterburner.loader.api.hud.HudLayer;
import com.afterburner.loader.api.hud.VanillaHud;

import java.util.Objects;

public final class HudApiImpl implements HudApi {
    private final String owner;

    public HudApiImpl(final String owner) {
        this.owner = owner;
    }

    @Override
    public boolean isAvailable() {
        return HudBridge.current().available();
    }

    @Override
    public void addLayer(final String name, final HudLayer layer) {
        HudBridge.current().addLayer(owner, Objects.requireNonNull(name, "name"), Objects.requireNonNull(layer, "layer"));
    }

    @Override
    public void removeLayer(final String name) {
        HudBridge.current().removeLayer(owner, name);
    }

    @Override
    public void hide(final VanillaHud element) {
        HudBridge.current().setHidden(owner, element, true);
    }

    @Override
    public void show(final VanillaHud element) {
        HudBridge.current().setHidden(owner, element, false);
    }

    @Override
    public void toast(final String title, final String description) {
        HudBridge.current().toast(title, description);
    }

    @Override
    public void actionBar(final String message) {
        HudBridge.current().actionBar(message);
    }

    public void dispose() {
        HudBridge.current().removeOwner(owner);
    }
}
