package com.afterburner.client.mixin.particle;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.ParticleCulling;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
public class ParticleFrameMixin {
	@Inject(method = "extract", at = @At("HEAD"))
	private void afterburner$beginFrame(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) return;
		ParticleCulling.beginFrame();
	}
}
