package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.memory.PackedUnihex;
import com.mojang.blaze3d.font.UnbakedGlyph;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UnihexProvider.class)
public abstract class UnihexPackMixin {
	@Shadow
	@Final
	@SuppressWarnings("rawtypes")
	private CodepointMap glyphs;
	@Unique
	private @Nullable PackedUnihex afterburner$packed;

	@Inject(method = "<init>", at = @At("TAIL"))
	@SuppressWarnings("unchecked")
	private void afterburner$pack(CodepointMap<?> loaded, CallbackInfo ci) {
		if (MixinFailures.failed(Features.PACKED_UNIFONT)) return;
		int[] bytes = {0};
		glyphs.forEach((codepoint, glyph) -> bytes[0] += PackedUnihex.bytesFor(((UnihexGlyphAccess) glyph).afterburner$contents()));
		PackedUnihex packed = new PackedUnihex(bytes[0]);
		glyphs.forEach((codepoint, glyph) -> {
			UnihexGlyphAccess g = (UnihexGlyphAccess) glyph;
			packed.add(codepoint, g.afterburner$contents(), g.afterburner$left(), g.afterburner$right());
		});
		if (Boolean.getBoolean("afterburner.checkUnifont")) {
			int[] checked = {0, 0};
			glyphs.forEach((codepoint, glyph) -> {
				UnihexGlyphAccess g = (UnihexGlyphAccess) glyph;
				checked[0]++;
				if (!packed.same(codepoint, g.afterburner$contents(), g.afterburner$left(), g.afterburner$right())) checked[1]++;
			});
			boolean sameSet = packed.codepoints().equals(glyphs.keySet());
			com.afterburner.Afterburner.LOGGER.info("Unifont check: {} glyphs packed into {} KB, {} different, same characters: {}", checked[0], bytes[0] >> 10, checked[1], sameSet);
		}
		afterburner$packed = packed;
		glyphs.clear();
	}

	@Overwrite
	public @Nullable UnbakedGlyph getGlyph(int codepoint) {
		PackedUnihex packed = afterburner$packed;
		return packed != null ? packed.glyph(codepoint) : (UnbakedGlyph) glyphs.get(codepoint);
	}

	@Overwrite
	public IntSet getSupportedGlyphs() {
		PackedUnihex packed = afterburner$packed;
		return packed != null ? packed.codepoints() : glyphs.keySet();
	}
}
