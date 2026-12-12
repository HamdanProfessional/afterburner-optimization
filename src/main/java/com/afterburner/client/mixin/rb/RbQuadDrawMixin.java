package com.afterburner.client.mixin.rb;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.CheckCounter;
import com.afterburner.client.render.ParticleQuads;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(QuadParticleRenderState.class)
public abstract class RbQuadDrawMixin {
	@Unique
	private static final boolean afterburner$CHECK = Boolean.getBoolean("afterburner.checkParticleQuads");
	@Unique
	private static final CheckCounter afterburner$COUNTER = new CheckCounter("particleQuads");
	@Unique
	private final Quaternionf afterburner$rotation = new Quaternionf();
	@Unique
	private final Vector3f afterburner$vector = new Vector3f();

	@WrapMethod(method = "renderRotatedQuad")
	private void afterburner$quad(VertexConsumer builder, float x, float y, float z, float xRot, float yRot, float zRot, float wRot, float scale,
			float u0, float u1, float v0, float v1, int color, int lightCoords, Operation<Void> original) {
		if (MixinFailures.failed(Features.QUAD_PARTICLE_SCRATCH)) {
			original.call(builder, x, y, z, xRot, yRot, zRot, wRot, scale, u0, u1, v0, v1, color, lightCoords);
			return;
		}
		if (afterburner$CHECK) {
			afterburner$compare(x, y, z, xRot, yRot, zRot, wRot, scale);
			original.call(builder, x, y, z, xRot, yRot, zRot, wRot, scale, u0, u1, v0, v1, color, lightCoords);
			return;
		}
		Quaternionf rotation = ParticleQuads.rotation(afterburner$rotation, xRot, yRot, zRot, wRot);
		Vector3f s = afterburner$vector;
		ParticleQuads.corner(rotation, s, x, y, z, 1.0F, -1.0F, scale);
		builder.addVertex(s.x(), s.y(), s.z()).setUv(u1, v1).setColor(color).setLight(lightCoords);
		ParticleQuads.corner(rotation, s, x, y, z, 1.0F, 1.0F, scale);
		builder.addVertex(s.x(), s.y(), s.z()).setUv(u1, v0).setColor(color).setLight(lightCoords);
		ParticleQuads.corner(rotation, s, x, y, z, -1.0F, 1.0F, scale);
		builder.addVertex(s.x(), s.y(), s.z()).setUv(u0, v0).setColor(color).setLight(lightCoords);
		ParticleQuads.corner(rotation, s, x, y, z, -1.0F, -1.0F, scale);
		builder.addVertex(s.x(), s.y(), s.z()).setUv(u0, v1).setColor(color).setLight(lightCoords);
	}

	@Unique
	private void afterburner$compare(float x, float y, float z, float xRot, float yRot, float zRot, float wRot, float scale) {
		Quaternionf fresh = new Quaternionf(xRot, yRot, zRot, wRot);
		Quaternionf rotation = ParticleQuads.rotation(afterburner$rotation, xRot, yRot, zRot, wRot);
		float[][] corners = {{1.0F, -1.0F}, {1.0F, 1.0F}, {-1.0F, 1.0F}, {-1.0F, -1.0F}};
		for (float[] c : corners) {
			Vector3f game = new Vector3f(c[0], c[1], 0.0F).rotate(fresh).mul(scale).add(x, y, z);
			Vector3f mine = ParticleQuads.corner(rotation, afterburner$vector, x, y, z, c[0], c[1], scale);
			boolean same = Float.floatToRawIntBits(game.x) == Float.floatToRawIntBits(mine.x) && Float.floatToRawIntBits(game.y) == Float.floatToRawIntBits(mine.y)
					&& Float.floatToRawIntBits(game.z) == Float.floatToRawIntBits(mine.z);
			if (same) afterburner$COUNTER.same();
			else afterburner$COUNTER.differs(() -> "quad corner " + c[0] + "," + c[1] + " rot " + xRot + "," + yRot + "," + zRot + "," + wRot + ": game " + game + " mine " + mine);
		}
	}
}
