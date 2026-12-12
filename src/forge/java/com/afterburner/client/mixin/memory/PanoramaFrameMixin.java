package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.memory.PanoramaIdle;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class PanoramaFrameMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void afterburner$count(CallbackInfo ci) {
		if (MixinFailures.failed(Features.GPU_IDLE_MEMORY)) return;
		PanoramaIdle.frame();
	}
}
