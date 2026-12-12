package com.afterburner.loader.api.menu;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

public interface MenuHandle {
    ServerPlayer player();

    Container contents();

    void set(int slot, ItemStack stack);

    void button(int slot, ItemStack icon, Consumer<MenuClick> onClick);

    boolean isOpen();

    void retitle(Component title);

    void close();
}
