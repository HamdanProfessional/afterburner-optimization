package com.afterburner.loader.api.menu;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;

public interface Menus {
    ChestMenuBuilder chest(Component title, int rows);

    void openContainer(ServerPlayer player, Component title, Container container);

    void openCrafting(ServerPlayer player);

    void openAnvil(ServerPlayer player);

    void openEnchanting(ServerPlayer player);

    void openSmithing(ServerPlayer player);

    void openStonecutter(ServerPlayer player);

    void openGrindstone(ServerPlayer player);

    void openLoom(ServerPlayer player);

    void openCartography(ServerPlayer player);

    void openEnderChest(ServerPlayer player);

    void close(ServerPlayer player);
}
