package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SignRenderer.class)
public class SignEmptyLineMixin {
	@WrapOperation(method = "renderSignText", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/Font;drawInBatch(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I"))
	private int afterburner$skipEmpty(Font font, FormattedCharSequence line, float x, float y, int color, boolean shadow, Matrix4f pose,
			MultiBufferSource buffers, Font.DisplayMode mode, int background, int light, Operation<Integer> original) {
		if (!MixinFailures.failed(Features.SIGN_EMPTY_LINES) && line.accept((index, style, codePoint) -> false)) return 0;
		return original.call(font, line, x, y, color, shadow, pose, buffers, mode, background, light);
	}

	@WrapOperation(method = "renderSignText", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/Font;drawInBatch8xOutline(Lnet/minecraft/util/FormattedCharSequence;FFIILorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private void afterburner$skipEmptyOutlined(Font font, FormattedCharSequence line, float x, float y, int color, int outline, Matrix4f pose,
			MultiBufferSource buffers, int light, Operation<Void> original) {
		if (!MixinFailures.failed(Features.SIGN_EMPTY_LINES) && line.accept((index, style, codePoint) -> false)) return;
		original.call(font, line, x, y, color, outline, pose, buffers, light);
	}
}
