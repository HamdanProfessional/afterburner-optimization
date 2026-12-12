package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.memory.PanoramaIdle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CubeMap.class)
public abstract class PanoramaReleaseMixin {
	@Shadow
	@Final
	private Identifier location;

	@Inject(method = "render", at = @At("HEAD"))
	private void afterburner$bringBack(Minecraft minecraft, float pitch, float yaw, CallbackInfo ci) {
		if (MixinFailures.failed(Features.GPU_IDLE_MEMORY)) return;
		PanoramaIdle.beforeDraw(this.location);
	}
}
