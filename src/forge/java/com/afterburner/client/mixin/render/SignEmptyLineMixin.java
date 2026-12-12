package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractSignRenderer.class)
public class SignEmptyLineMixin {
	@WrapOperation(method = "submitSignText", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitText(Lcom/mojang/blaze3d/vertex/PoseStack;FFLnet/minecraft/util/FormattedCharSequence;ZLnet/minecraft/client/gui/Font$DisplayMode;IIII)V"))
	private void afterburner$skipEmpty(SubmitNodeCollector collector, PoseStack pose, float x, float y, FormattedCharSequence line, boolean shadow,
			Font.DisplayMode mode, int light, int color, int background, int outline, Operation<Void> original) {
		if (!MixinFailures.failed(Features.SIGN_EMPTY_LINES) && line.accept((index, style, codePoint) -> false)) return;
		original.call(collector, pose, x, y, line, shadow, mode, light, color, background, outline);
	}
}
