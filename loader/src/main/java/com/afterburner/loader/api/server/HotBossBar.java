package com.afterburner.loader.api.server;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public interface HotBossBar {
    HotBossBar title(Component title);

    HotBossBar progress(float progress);

    HotBossBar color(String color);

    HotBossBar style(String style);

    HotBossBar visible(boolean visible);

    HotBossBar darkenSky(boolean darken);

    HotBossBar addPlayer(ServerPlayer player);

    HotBossBar removePlayer(ServerPlayer player);

    HotBossBar showToAll(boolean all);

    void remove();
}
