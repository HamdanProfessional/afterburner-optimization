package com.afterburner.mixin.client;

import com.afterburner.DevCounters;
import com.llamalad7.mixinextras.injector.WrapWithCondition;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleManager.class)
public abstract class ParticleCullingMixin {
	@Unique
	private Frustum afterburner$view;
	@Unique
	private boolean afterburner$viewSet;

	@Inject(method = "renderParticles", at = @At("HEAD"))
	private void afterburner$newFrame(Entity entity, float partialTicks, CallbackInfo ci) {
		afterburner$viewSet = false;
	}

	@WrapWithCondition(method = "renderParticles", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/particle/Particle;renderParticle(Lnet/minecraft/client/renderer/BufferBuilder;Lnet/minecraft/entity/Entity;FFFFFF)V"))
	private boolean afterburner$inView(Particle particle, BufferBuilder buffer, Entity entity, float partialTicks, float rx, float rz, float ryz, float rxy, float rxz) {
		if (!particle.getClass().getName().startsWith("net.minecraft.")) return true;
		if (!afterburner$viewSet) {
			afterburner$viewSet = true;
			afterburner$view = null;
			if (ClippingHelperAccessor.afterburner$current() != null) {
				Frustum view = new Frustum(ClippingHelperAccessor.afterburner$current());
				view.setPosition(Particle.interpPosX, Particle.interpPosY, Particle.interpPosZ);
				afterburner$view = view;
			}
		}
		if (afterburner$view == null) return true;
		double grow = 2.0D + 0.1D * Math.abs(((ParticleAccessor) particle).afterburner$scale());
		boolean draw = afterburner$view.isBoundingBoxInFrustum(particle.getBoundingBox().grow(grow));
		if (DevCounters.ON) (draw ? DevCounters.PARTICLES_DRAWN : DevCounters.PARTICLES_SKIPPED).increment();
		return draw;
	}
}
