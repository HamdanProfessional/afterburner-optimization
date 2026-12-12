package com.afterburner.loader.client.hud;

import com.afterburner.loader.api.hud.HudCanvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class HudCanvasImpl implements HudCanvas {
    private final Minecraft minecraft;
    private final GuiGraphicsExtractor graphics;
    private final Font font;
    private int depth;

    HudCanvasImpl(final Minecraft minecraft, final GuiGraphicsExtractor graphics) {
        this.minecraft = minecraft;
        this.graphics = graphics;
        this.font = minecraft.font;
    }

    void restore() {
        while (depth > 0) {
            graphics.pose().popMatrix();
            depth--;
        }
    }

    private static int opaque(final int color) {
        return (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
    }

    private static Identifier id(final String value) {
        final Identifier id = Identifier.tryParse(value);
        if (id == null) {
            throw new IllegalArgumentException("Invalid id '" + value + "'");
        }
        return id;
    }

    @Override
    public int width() {
        return graphics.guiWidth();
    }

    @Override
    public int height() {
        return graphics.guiHeight();
    }

    @Override
    public Player player() {
        return minecraft.player;
    }

    @Override
    public Level level() {
        return minecraft.level;
    }

    @Override
    public int textWidth(final String text) {
        return font.width(text);
    }

    @Override
    public int textWidth(final Component text) {
        return font.width(text);
    }

    @Override
    public int lineHeight() {
        return font.lineHeight;
    }

    @Override
    public void text(final String text, final int x, final int y, final int color) {
        graphics.text(font, text, x, y, opaque(color), true);
    }

    @Override
    public void text(final String text, final int x, final int y, final int color, final boolean shadow) {
        graphics.text(font, text, x, y, opaque(color), shadow);
    }

    @Override
    public void text(final Component text, final int x, final int y, final int color, final boolean shadow) {
        graphics.text(font, text, x, y, opaque(color), shadow);
    }

    @Override
    public void centeredText(final String text, final int centerX, final int y, final int color) {
        graphics.text(font, text, centerX - font.width(text) / 2, y, opaque(color), true);
    }

    @Override
    public void rightText(final String text, final int rightX, final int y, final int color) {
        graphics.text(font, text, rightX - font.width(text), y, opaque(color), true);
    }

    @Override
    public void fill(final int x1, final int y1, final int x2, final int y2, final int color) {
        graphics.fill(x1, y1, x2, y2, color);
    }

    @Override
    public void gradient(final int x1, final int y1, final int x2, final int y2, final int topColor,
                         final int bottomColor) {
        graphics.fillGradient(x1, y1, x2, y2, topColor, bottomColor);
    }

    @Override
    public void outline(final int x, final int y, final int width, final int height, final int color) {
        graphics.outline(x, y, width, height, color);
    }

    @Override
    public void bar(final int x, final int y, final int width, final int height, final float progress,
                    final int background, final int foreground) {
        graphics.fill(x, y, x + width, y + height, background);
        final int filled = Math.round(width * Math.max(0.0F, Math.min(1.0F, progress)));
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + height, foreground);
        }
    }

    @Override
    public void item(final ItemStack stack, final int x, final int y) {
        graphics.item(stack, x, y);
    }

    @Override
    public void itemWithDecorations(final ItemStack stack, final int x, final int y) {
        graphics.item(stack, x, y);
        graphics.itemDecorations(font, stack, x, y);
    }

    @Override
    public void sprite(final String spriteId, final int x, final int y, final int width, final int height) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, id(spriteId), x, y, width, height);
    }

    @Override
    public void texture(final String textureId, final int x, final int y, final int width, final int height) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, id(textureId), x, y, 0.0F, 0.0F, width, height, width, height);
    }

    @Override
    public void push() {
        graphics.pose().pushMatrix();
        depth++;
    }

    @Override
    public void pop() {
        if (depth > 0) {
            graphics.pose().popMatrix();
            depth--;
        }
    }

    @Override
    public void translate(final float x, final float y) {
        graphics.pose().translate(x, y);
    }

    @Override
    public void scale(final float x, final float y) {
        graphics.pose().scale(x, y);
    }
}
