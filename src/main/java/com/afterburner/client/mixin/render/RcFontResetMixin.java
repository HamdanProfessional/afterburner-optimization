package com.afterburner.client.mixin.render;

import com.afterburner.client.gui.TextMemo;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontSet.class)
public class RcFontResetMixin {
	@Inject(method = "reload(Ljava/util/Set;)V", at = @At("HEAD"))
	private void afterburner$fontsChanged(java.util.Set<?> options, CallbackInfo ci) {
		TextMemo.fontsChanged();
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void afterburner$fontClosed(CallbackInfo ci) {
		TextMemo.fontsChanged();
	}
}
