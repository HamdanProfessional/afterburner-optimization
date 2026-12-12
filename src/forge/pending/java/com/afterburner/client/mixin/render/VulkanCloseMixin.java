package com.afterburner.client.mixin.render;

import com.afterburner.client.render.OcclusionCulling;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VulkanDevice.class)
public class VulkanCloseMixin {
	@Inject(method = "close", at = @At("HEAD"))
	private void afterburner$releaseOcclusion(CallbackInfo ci) {
		OcclusionCulling.closeVulkan();
	}
}
