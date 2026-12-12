package com.afterburner.labs.mixin.shader;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(GlStateManager.class)
public class TextureUnitsMixin {
	private static final int UNITS = 64;

	@ModifyConstant(method = "<clinit>", constant = @Constant(intValue = 12), require = 0)
	private static int afterburner$moreUnits(int units) {
		return Math.max(units, UNITS);
	}
}
