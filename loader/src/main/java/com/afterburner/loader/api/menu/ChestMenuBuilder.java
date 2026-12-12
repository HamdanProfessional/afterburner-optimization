package com.afterburner.loader.api.menu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

public interface ChestMenuBuilder {
    ChestMenuBuilder button(int slot, ItemStack icon, Consumer<MenuClick> onClick);

    ChestMenuBuilder item(int slot, ItemStack stack);

    ChestMenuBuilder fill(ItemStack stack);

    ChestMenuBuilder storage();

    ChestMenuBuilder onClose(OnClose callback);

    MenuHandle open(ServerPlayer player);

    @FunctionalInterface
    interface OnClose {
        void closed(ServerPlayer player, Container contents);
    }
}
