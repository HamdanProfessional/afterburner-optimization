package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.gui.TextMemo;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GuiGraphicsExtractor.class)
public abstract class RcTextOrderMixin {
	@WrapMethod(method = "text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V")
	private void afterburner$memoOrder(Font font, @Nullable String str, int x, int y, int color, boolean dropShadow, Operation<Void> original) {
		if (str != null && !MixinFailures.failed(Features.TEXT_CACHE)) {
			TextMemo.Seq seq = TextMemo.order(str);
			if (seq != null) {
				((GuiGraphicsExtractor) (Object) this).text(font, seq, x, y, color, dropShadow);
				return;
			}
		}
		original.call(font, str, x, y, color, dropShadow);
	}
}
