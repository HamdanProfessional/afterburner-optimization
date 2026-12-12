package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import org.jspecify.annotations.Nullable;

public record MetricsOnlyGlyph(GlyphInfo info) implements BakedGlyph {
    @Override
    public TextRenderable.@Nullable Styled createGlyph(final float x, final float y, final int color, final int shadowColor,
            final Style style, final float boldOffset, final float shadowOffset) {
        return null;
    }
}
