package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.gui.TextMemo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiTextRenderState.class)
public class RcTextPrepareMixin {
	@WrapOperation(method = "ensurePrepared",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;"))
	private Font.PreparedText afterburner$memoPrepare(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow, boolean includeEmpty,
			int background, Operation<Font.PreparedText> original) {
		if (text instanceof TextMemo.Seq seq && !MixinFailures.failed(Features.TEXT_CACHE)) {
			return TextMemo.prepare(font, seq, x, y, color, shadow, includeEmpty, background, () -> original.call(font, text, x, y, color, shadow, includeEmpty, background));
		}
		return original.call(font, text, x, y, color, shadow, includeEmpty, background);
	}
}
