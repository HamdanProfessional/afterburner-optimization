package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Style;
import org.joml.Matrix4f;

public class LegacyBakedGlyph {
    private static final Style ITALIC = Style.EMPTY.withItalic(true);

    private final BakedGlyph glyph;
    private final EffectGlyph effect;

    LegacyBakedGlyph(final BakedGlyph glyph, final EffectGlyph effect) {
        this.glyph = glyph;
        this.effect = effect;
    }

    private static int channel(final float value) {
        return Math.round(Math.max(0.0F, Math.min(1.0F, value)) * 255.0F);
    }

    static int argb(final float r, final float g, final float b, final float a) {
        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    public RenderType renderType(final Font.DisplayMode mode) {
        if (glyph != null) {
            final TextRenderable renderable = glyph.createGlyph(0.0F, 0.0F, -1, 0, Style.EMPTY, 0.0F, 0.0F);
            if (renderable != null) {
                return renderable.renderType(mode);
            }
        }
        return effect.createEffect(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1, 0, 0.0F).renderType(mode);
    }

    public void render(final boolean italic, final float x, final float y, final Matrix4f pose, final VertexConsumer buffer,
            final float r, final float g, final float b, final float a, final int light) {
        if (glyph == null) {
            return;
        }
        final TextRenderable renderable = glyph.createGlyph(x, y, argb(r, g, b, a), 0, italic ? ITALIC : Style.EMPTY, 0.0F, 0.0F);
        if (renderable != null) {
            renderable.render(pose, buffer, light, false);
        }
    }

    public void renderEffect(final LegacyGlyphEffect quad, final Matrix4f pose, final VertexConsumer buffer, final int light) {
        effect.createEffect(quad.x0, quad.y0, quad.x1, quad.y1, quad.depth, argb(quad.r, quad.g, quad.b, quad.a), 0, 0.0F)
                .render(pose, buffer, light, false);
    }
}
