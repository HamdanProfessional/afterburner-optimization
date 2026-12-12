package com.afterburner.client.mixin;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.gui.GuiCoverage;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(GuiRenderState.class)
public abstract class GuiOverlapMixin {
	@Inject(method = "hasIntersection", at = @At("HEAD"), cancellable = true)
	private void afterburner$ruleOut(ScreenRectangle bounds, List<?> states, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FAST_GUI)) return;
		if (states instanceof GuiCoverage<?> covered && !covered.mayOverlap(bounds)) cir.setReturnValue(false);
	}
}
