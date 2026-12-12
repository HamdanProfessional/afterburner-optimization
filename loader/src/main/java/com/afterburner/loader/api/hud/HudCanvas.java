package com.afterburner.loader.api.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public interface HudCanvas {
    int width();

    int height();

    Player player();

    Level level();

    int textWidth(String text);

    int textWidth(Component text);

    int lineHeight();

    void text(String text, int x, int y, int color);

    void text(String text, int x, int y, int color, boolean shadow);

    void text(Component text, int x, int y, int color, boolean shadow);

    void centeredText(String text, int centerX, int y, int color);

    void rightText(String text, int rightX, int y, int color);

    void fill(int x1, int y1, int x2, int y2, int color);

    void gradient(int x1, int y1, int x2, int y2, int topColor, int bottomColor);

    void outline(int x, int y, int width, int height, int color);

    void bar(int x, int y, int width, int height, float progress, int background, int foreground);

    void item(ItemStack stack, int x, int y);

    void itemWithDecorations(ItemStack stack, int x, int y);

    void sprite(String spriteId, int x, int y, int width, int height);

    void texture(String textureId, int x, int y, int width, int height);

    void push();

    void pop();

    void translate(float x, float y);

    void scale(float x, float y);
}
