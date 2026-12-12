package com.afterburner.loader.api.server;

import net.minecraft.network.chat.Component;

import java.util.List;

public interface HotSidebar {
    HotSidebar title(Component title);

    HotSidebar lines(List<Component> lines);

    HotSidebar line(int index, Component line);

    HotSidebar clear();

    void remove();
}
