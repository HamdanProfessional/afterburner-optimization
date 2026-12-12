package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.mojang.blaze3d.ProjectionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ProjectionType.class)
public class PackLayeringMixin {
	@Unique
	private static final float AFTERBURNER$PACK_LAYERING = 8.0F;

	@ModifyVariable(method = "applyLayeringTransform", at = @At("HEAD"), argsOnly = true)
	private float afterburner$packLayering(float bias) {
		return Shaderpacks.active() ? bias * AFTERBURNER$PACK_LAYERING : bias;
	}
}
