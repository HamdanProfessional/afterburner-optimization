package com.afterburner.client.mixin.render;

import com.afterburner.client.render.OutlineScale;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.SamplerCache;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderTarget.class)
public class OutlineSmoothMixin {
	@WrapOperation(method = "blitAndBlendToTexture", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/SamplerCache;getClampToEdge(Lcom/mojang/renderpearl/api/textures/FilterMode;)Lcom/mojang/renderpearl/api/textures/GpuSampler;"), require = 0)
	private GpuSampler afterburner$smooth(SamplerCache cache, FilterMode mode, Operation<GpuSampler> original) {
		return original.call(cache, OutlineScale.blitting ? FilterMode.LINEAR : mode);
	}
}
