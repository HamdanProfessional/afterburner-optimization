package com.afterburner.client.mixin.particle;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.ParticleCulling;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ParticleEngine.class)
public class ParticleCullingMixin {
	@WrapOperation(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/particle/Particle;render(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/Camera;F)V"))
	private void afterburner$cull(Particle particle, VertexConsumer buffer, Camera camera, float partialTick, Operation<Void> original) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) { original.call(particle, buffer, camera, partialTick); return; }
		if (!ParticleCulling.skip(particle, partialTick)) original.call(particle, buffer, camera, partialTick);
	}
}
