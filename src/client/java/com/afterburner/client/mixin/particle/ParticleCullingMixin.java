package com.afterburner.client.mixin.particle;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.ParticleCulling;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(QuadParticleGroup.class)
public class ParticleCullingMixin {
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/culling/Frustum;pointInFrustum(DDD)Z"))
	private boolean afterburner$cull(boolean inView, @Local SingleQuadParticle particle, @Local(argsOnly = true) float partialTick) {
		if (!inView || MixinFailures.failed(Features.FAST_PARTICLES)) return inView;
		ParticleAccessor p = (ParticleAccessor) particle;
		double x = p.afterburner$x(), y = p.afterburner$y(), z = p.afterburner$z();
		double r = particle.getQuadSize(partialTick) * 1.5;
		return !ParticleCulling.hidden(Math.min(p.afterburner$xo(), x) - r, Math.min(p.afterburner$yo(), y) - r, Math.min(p.afterburner$zo(), z) - r,
				Math.max(p.afterburner$xo(), x) + r, Math.max(p.afterburner$yo(), y) + r, Math.max(p.afterburner$zo(), z) + r);
	}
}
