package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.FogCull;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

@Mixin(FogRenderer.class)
public class ReFogSetMixin {
	@Inject(method = "updateBuffer", at = @At("HEAD"))
	private void afterburner$fogSet(ByteBuffer buffer, int offset, Vector4f color, float environmentalStart, float environmentalEnd, float renderDistanceStart,
			float renderDistanceEnd, float skyEnd, float cloudEnd, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FOG_SECTION_CULL)) return;
		FogCull.fogSet(color.w(), environmentalStart, environmentalEnd, renderDistanceStart, renderDistanceEnd);
	}
}
