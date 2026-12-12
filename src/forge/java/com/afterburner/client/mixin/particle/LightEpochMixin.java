package com.afterburner.client.mixin.particle;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.ParticleCulling;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
public class LightEpochMixin {
	@Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"))
	private void afterburner$changed(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) return;
		ParticleCulling.lightEpoch++;
	}
}
