package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.RegionFrustum;
import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ViewArea.class)
public class SectionMoveMixin {
	@Inject(method = "repositionCamera", at = @At("HEAD"))
	private void afterburner$moved(double x, double z, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return;
		RegionFrustum.moved();
	}
}
