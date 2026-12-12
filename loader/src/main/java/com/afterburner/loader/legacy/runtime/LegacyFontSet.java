package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;

import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

public class LegacyFontSet {
    private static final RandomSource RANDOM = RandomSource.createThreadLocalInstance();

    private final GlyphSource source;
    private final EffectGlyph effect;

    private LegacyFontSet(final GlyphSource source, final EffectGlyph effect) {
        this.source = source;
        this.effect = effect;
    }

    private static final class Access {
        static final MethodHandle PROVIDER;

        static {
            try {
                PROVIDER = MethodHandles.privateLookupIn(Font.class, MethodHandles.lookup())
                        .findGetter(Font.class, "provider", Font.Provider.class);
            } catch (final ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    public static LegacyFontSet of(final Font font, final Identifier id) {
        final Font.Provider provider;
        try {
            provider = (Font.Provider) Access.PROVIDER.invokeExact(font);
        } catch (final Throwable e) {
            throw new IllegalStateException("Can't read the font's glyphs", e);
        }
        return new LegacyFontSet(provider.glyphs(new FontDescription.Resource(id)), provider.effect());
    }

    public LegacyBakedGlyph getGlyph(final int codePoint) {
        return new LegacyBakedGlyph(source.getGlyph(codePoint), effect);
    }

    public GlyphInfo getGlyphInfo(final int codePoint, final boolean filterFishyGlyphs) {
        return source.getGlyph(codePoint).info();
    }

    public LegacyBakedGlyph getRandomGlyph(final GlyphInfo info) {
        return new LegacyBakedGlyph(source.getRandomGlyph(RANDOM, Mth.ceil(info.getAdvance(false))), effect);
    }

    public LegacyBakedGlyph whiteGlyph() {
        return new LegacyBakedGlyph(null, effect);
    }
}
