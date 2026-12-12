package com.afterburner.loader.api.server;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public interface ServerHud {
    void title(ServerPlayer player, Component title, Component subtitle, int fadeInTicks, int stayTicks,
               int fadeOutTicks);

    void titleAll(Component title, Component subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks);

    void actionBar(ServerPlayer player, Component message);

    void actionBarAll(Component message);

    void broadcast(Component message);

    HotBossBar bossBar(String name, Component title, String color, String style);

    HotSidebar sidebar(Component title);
}
