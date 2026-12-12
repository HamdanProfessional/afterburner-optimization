package com.afterburner.client.mixin.rb;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.CheckCounter;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(SingleQuadParticle.class)
public abstract class RbQuadRotationMixin {
	@Unique
	private static final boolean afterburner$CHECK = Boolean.getBoolean("afterburner.checkParticleQuads");
	@Unique
	private static final CheckCounter afterburner$COUNTER = new CheckCounter("particleRotations");
	@Unique
	private static final Quaternionf afterburner$ROTATION = new Quaternionf();

	@Shadow
	protected float roll;
	@Shadow
	protected float oRoll;

	@Shadow
	public abstract SingleQuadParticle.FacingCameraMode getFacingCameraMode();

	@Shadow
	protected abstract void extractRotatedQuad(QuadParticleRenderState state, Camera camera, Quaternionf rotation, float partialTickTime);

	@WrapMethod(method = "extract")
	private void afterburner$extract(QuadParticleRenderState state, Camera camera, float partialTickTime, Operation<Void> original) {
		if (MixinFailures.failed(Features.QUAD_PARTICLE_SCRATCH)) {
			original.call(state, camera, partialTickTime);
			return;
		}
		Quaternionf rotation = afterburner$ROTATION.identity();
		this.getFacingCameraMode().setRotation(rotation, camera, partialTickTime);
		if (this.roll != 0.0F) {
			rotation.rotateZ(Mth.lerp(partialTickTime, this.oRoll, this.roll));
		}
		if (afterburner$CHECK) {
			Quaternionf game = new Quaternionf();
			this.getFacingCameraMode().setRotation(game, camera, partialTickTime);
			if (this.roll != 0.0F) {
				game.rotateZ(Mth.lerp(partialTickTime, this.oRoll, this.roll));
			}
			boolean same = Float.floatToRawIntBits(game.x) == Float.floatToRawIntBits(rotation.x) && Float.floatToRawIntBits(game.y) == Float.floatToRawIntBits(rotation.y)
					&& Float.floatToRawIntBits(game.z) == Float.floatToRawIntBits(rotation.z) && Float.floatToRawIntBits(game.w) == Float.floatToRawIntBits(rotation.w);
			if (same) afterburner$COUNTER.same();
			else afterburner$COUNTER.differs(() -> "rotation game " + game + " mine " + rotation);
		}
		this.extractRotatedQuad(state, camera, rotation, partialTickTime);
	}
}
