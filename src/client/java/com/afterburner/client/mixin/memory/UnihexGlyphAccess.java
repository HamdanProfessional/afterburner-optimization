package com.afterburner.client.mixin.memory;

import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.font.providers.UnihexProvider$Glyph")
public interface UnihexGlyphAccess {
	@Accessor("contents")
	UnihexProvider.LineData afterburner$contents();

	@Accessor("left")
	int afterburner$left();

	@Accessor("right")
	int afterburner$right();
}
