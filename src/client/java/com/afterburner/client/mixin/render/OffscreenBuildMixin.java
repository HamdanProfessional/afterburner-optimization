package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.OffscreenBuilds;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class OffscreenBuildMixin {
	@Inject(method = {"setSectionRangeDirty", "setSectionDirtyWithNeighbors"}, at = @At("HEAD"))
	private void afterburner$chunkOrLight(CallbackInfo ci) {
		if (MixinFailures.failed(Features.OFFSCREEN_BUILDS)) return;
		OffscreenBuilds.changed();
	}

	@Inject(method = "compileSections", at = @At("TAIL"))
	private void afterburner$buildOffscreen(Camera camera, CallbackInfo ci) {
		if (MixinFailures.failed(Features.OFFSCREEN_BUILDS)) return;
		OffscreenBuilds.schedule((LevelRenderer) (Object) this, camera.position());
	}
}
