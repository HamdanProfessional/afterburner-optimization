package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackIds;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SubmitNodeCollection.class)
public class IdSubmitMixin {
	@ModifyVariable(method = "submitModel", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int afterburner$modelOverlay(int overlayCoords) {
		return PackIds.overlay(overlayCoords);
	}

	@ModifyVariable(method = "submitCrumblingOverlay", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int afterburner$crumblingOverlay(int overlayCoords) {
		return PackIds.overlay(overlayCoords);
	}

	@ModifyVariable(method = "submitBlockModel", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int afterburner$blockModelOverlay(int overlayCoords) {
		return PackIds.overlay(overlayCoords);
	}

	@ModifyVariable(method = "submitItem", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int afterburner$itemOverlay(int overlayCoords) {
		return PackIds.overlay(overlayCoords);
	}

	@ModifyExpressionValue(method = "submitModel", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/texture/OverlayTexture;NO_OVERLAY:I"))
	private int afterburner$modelOutlineOverlay(int none) {
		return PackIds.overlay(none);
	}

	@ModifyExpressionValue(method = "submitBlockModel", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/texture/OverlayTexture;NO_OVERLAY:I"))
	private int afterburner$blockModelOutlineOverlay(int none) {
		return PackIds.overlay(none);
	}

	@ModifyExpressionValue(method = "submitItem", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/texture/OverlayTexture;NO_OVERLAY:I"))
	private int afterburner$itemOutlineOverlay(int none) {
		return PackIds.overlay(none);
	}
}
