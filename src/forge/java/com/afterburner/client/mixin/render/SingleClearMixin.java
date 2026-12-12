package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.afterburner.client.render.SingleClear;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class SingleClearMixin {
	@WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;ILcom/mojang/blaze3d/textures/GpuTexture;D)V", ordinal = 0))
	private void afterburner$holdFirstClear(CommandEncoder encoder, GpuTexture color, int colour, GpuTexture depth, double clearDepth, Operation<Void> original) {
		if (!MixinFailures.failed(Features.SINGLE_CLEAR) && Features.SINGLE_CLEAR.enabled() && !Addons.shaderPackActive()) {
			SingleClear.defer(color, colour, depth, clearDepth);
			return;
		}
		original.call(encoder, color, colour, depth, clearDepth);
	}

	@WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen()V"))
	private void afterburner$flushBeforeBlit(RenderTarget target, Operation<Void> original) {
		SingleClear.flush();
		original.call(target);
	}
}
