package com.afterburner.loader.api.menu;

import net.minecraft.server.level.ServerPlayer;

public interface MenuClick {
    ServerPlayer player();

    int slot();

    int button();

    boolean isShiftClick();

    boolean isRightClick();

    MenuHandle menu();

    void close();
}
