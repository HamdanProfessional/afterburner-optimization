package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackClouds;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public class ToggleCloudsMixin {
	@Shadow
	private CloudRenderer.@Nullable TextureData texture;

	@Inject(method = "prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V", at = @At("HEAD"), cancellable = true)
	private void afterburner$packPrepare(int color, CloudStatus cloudStatus, float bottomY, int range, Vec3 cameraPosition, long gameTime,
			float partialTicks, CallbackInfo ci) {
		CloudRenderer.TextureData data = this.texture;
		if (data != null && PackClouds.prepare(data.cells(), data.width(), data.height(), color, cloudStatus, bottomY, range, cameraPosition, gameTime,
				partialTicks)) {
			ci.cancel();
		}
	}

	@Inject(method = "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V", at = @At("HEAD"), cancellable = true)
	private void afterburner$packRender(CloudStatus cloudStatus, RenderPass renderPass, CallbackInfo ci) {
		if (PackClouds.render(renderPass)) ci.cancel();
	}
}
