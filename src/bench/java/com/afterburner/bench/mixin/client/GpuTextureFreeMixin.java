package com.afterburner.bench.mixin.client;

import com.afterburner.bench.client.GpuMemoryLog;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlTexture.class)
public class GpuTextureFreeMixin {
	@Inject(method = "destroyImmediately", at = @At("HEAD"))
	private void afterburner$free(CallbackInfo ci) {
		if (GpuMemoryLog.ENABLED) GpuMemoryLog.remove(this);
	}
}
