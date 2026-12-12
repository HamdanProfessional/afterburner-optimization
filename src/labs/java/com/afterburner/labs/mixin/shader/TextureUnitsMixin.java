package com.afterburner.labs.mixin.shader;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GlStateManager.class)
public class TextureUnitsMixin {
	private static final int UNITS = 64;

	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "CONSTANT", args = "intValue=12"), require = 0)
	private static int afterburner$moreUnits(int units) {
		return Math.max(units, UNITS);
	}
}
