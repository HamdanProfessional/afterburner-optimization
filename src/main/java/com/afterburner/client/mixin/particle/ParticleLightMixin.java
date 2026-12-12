package com.afterburner.client.mixin.particle;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.ParticleCulling;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.particle.Particle;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Particle.class)
public class ParticleLightMixin {
	@Shadow
	protected double x;
	@Shadow
	protected double y;
	@Shadow
	protected double z;
	@Unique
	private int afterburner$lightX, afterburner$lightY, afterburner$lightZ, afterburner$light;
	@Unique
	private int afterburner$lightEpoch;
	@Unique
	private boolean afterburner$lightKept;

	@Inject(method = "getLightCoords", at = @At("HEAD"), cancellable = true)
	private void afterburner$keptLight(float partialTick, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) return;
		int bx = Mth.floor(this.x), by = Mth.floor(this.y), bz = Mth.floor(this.z);
		if (this.afterburner$lightKept && this.afterburner$lightEpoch == ParticleCulling.lightEpoch
				&& bx == this.afterburner$lightX && by == this.afterburner$lightY && bz == this.afterburner$lightZ) {
			cir.setReturnValue(this.afterburner$light);
			return;
		}
		this.afterburner$lightKept = false;
		this.afterburner$lightX = bx;
		this.afterburner$lightY = by;
		this.afterburner$lightZ = bz;
		this.afterburner$lightEpoch = ParticleCulling.lightEpoch;
	}

	@ModifyReturnValue(method = "getLightCoords", at = @At("RETURN"))
	private int afterburner$keepLight(int light) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) return light;
		if (!this.afterburner$lightKept) {
			this.afterburner$light = light;
			this.afterburner$lightKept = true;
		}
		return light;
	}
}
