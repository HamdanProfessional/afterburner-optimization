package com.afterburner.loader.api.hud;

public interface HudApi {
    boolean isAvailable();

    void addLayer(String name, HudLayer layer);

    void removeLayer(String name);

    void hide(VanillaHud element);

    void show(VanillaHud element);

    void toast(String title, String description);

    void actionBar(String message);
}
