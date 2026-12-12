package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteContents.AnimationState.class)
public class AnimationSteppedMixin {
	private static final String INTERPOLATE = "Lnet/minecraft/client/renderer/texture/SpriteContents$AnimatedTexture;interpolateFrames:Z";

	@WrapOperation(method = "needsToDraw", at = @At(value = "FIELD", target = INTERPOLATE))
	private boolean afterburner$stepDraw(SpriteContents.AnimatedTexture info, Operation<Boolean> original) {
		return MixinFailures.failed(Features.STEPPED_ANIMATIONS) && original.call(info);
	}

	@WrapOperation(method = "drawToAtlas", at = @At(value = "FIELD", target = INTERPOLATE))
	private boolean afterburner$stepBlit(SpriteContents.AnimatedTexture info, Operation<Boolean> original) {
		return MixinFailures.failed(Features.STEPPED_ANIMATIONS) && original.call(info);
	}
}
