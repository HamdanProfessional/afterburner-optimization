package com.afterburner.client.mixin.particle;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.ParticleCulling;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.function.Predicate;

@Mixin(LevelRenderer.class)
public class ParticleFrameMixin {
	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/particle/ParticleEngine;render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V"))
	private void afterburner$cullParticles(ParticleEngine engine, LightTexture light, Camera camera, float partialTick, Frustum frustum,
			Predicate<?> filter, Operation<Void> original) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) { original.call(engine, light, camera, partialTick, frustum, filter); return; }
		ParticleCulling.beginFrame((LevelRenderer) (Object) this);
		try {
			original.call(engine, light, camera, partialTick, frustum, filter);
		} finally {
			ParticleCulling.endFrame();
		}
	}
}
