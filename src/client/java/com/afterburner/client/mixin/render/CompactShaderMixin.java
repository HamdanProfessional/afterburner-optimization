package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.CompactVertices;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class CompactShaderMixin {
	@Inject(method = "reloadShaders", at = @At("TAIL"))
	private void afterburner$compactShaders(ResourceProvider provider, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return;
		CompactVertices.reload(provider);
	}
}
