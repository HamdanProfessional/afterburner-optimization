package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public abstract class RaSingleClearMixin {
	@Shadow @Final private GameRenderState gameRenderState;

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/renderpearl/api/textures/GpuTexture;Lorg/joml/Vector4fc;Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V", ordinal = 0))
	private void afterburner$firstClear(CommandEncoder encoder, GpuTexture color, Vector4fc colour, GpuTexture depth, double clearDepth, Operation<Void> original) {
		if (!MixinFailures.failed(Features.SINGLE_CLEAR) && Features.SINGLE_CLEAR.enabled() && this.gameRenderState.shouldRenderLevel && !Addons.shaderPackActive()) {
			return;
		}
		original.call(encoder, color, colour, depth, clearDepth);
	}
}
