package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.LateShaders;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class LateShadersFrameMixin {
	@Inject(method = "renderFrame", at = @At("HEAD"))
	private void afterburner$buildAhead(boolean advanceGameTime, CallbackInfo ci) {
		if (MixinFailures.failed(Features.LAZY_SHADERS)) return;
		LateShaders.frame((Minecraft) (Object) this, RenderSystemAccessor.afterburner$currentPipelineCache());
	}
}
