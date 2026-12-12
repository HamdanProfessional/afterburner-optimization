package com.afterburner.client.render;

import com.afterburner.Features;
import com.afterburner.client.Addons;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4fStack;

public final class ModelCulling {
	private static final float EDGE_ON = 1.0E-3F;
	public static Thread active;
	public static float eyeX, eyeY, eyeZ;

	private static final class Flag {
		static final boolean TRUE_EYE = Features.MODEL_TRUE_EYE.enabled();
	}

	private ModelCulling() {
	}

	public static boolean begin(RenderType type) {
		var pipeline = type.pipeline();
		if (!pipeline.isCull() || pipeline.getBlendFunction().isPresent()) return false;
		if (RenderSystem.getProjectionType() != ProjectionType.PERSPECTIVE) return false;
		if (Addons.shaderPackActive()) return false;
		Minecraft mc = Minecraft.getInstance();
		eyeX = eyeY = eyeZ = 0.0F;
		Entity cameraEntity = mc.getCameraEntity();
		if (mc.options.bobView().get() && cameraEntity instanceof AbstractClientPlayer player) {
			float partial = mc.gameRenderer.getMainCamera().getPartialTickTime();
			float bob = player.avatarState().getInterpolatedBob(partial);
			if (bobMovesEye(true, true, bob)) {
				if (!Flag.TRUE_EYE) return false;
				LocalPlayer local = mc.player;
				if (local == null) return false;
				float spin = Math.max(net.minecraft.util.Mth.lerp(partial, local.oPortalEffectIntensity, local.portalEffectIntensity),
						local.getEffectBlendFactor(MobEffects.NAUSEA, partial)) * mc.options.screenEffectScale().get().floatValue();
				if (spin > 0.0F) return false;
				if (!bobbedEye(player.avatarState().getBackwardsInterpolatedWalkDistance(partial), bob, EYE)) return false;
				eyeX = EYE[0];
				eyeY = EYE[1];
				eyeZ = EYE[2];
			}
		}
		Matrix4fStack view = RenderSystem.getModelViewStack();
		return viewKeepsCameraAtOrigin(view.m30(), view.m31(), view.m32(), view.determinant3x3());
	}

	private static final float[] EYE = new float[3];

	public static boolean bobbedEye(float walkDistance, float bob, float[] out) {
		float pi = (float) Math.PI;
		org.joml.Matrix4f m = new org.joml.Matrix4f();
		m.translate(net.minecraft.util.Mth.sin(walkDistance * pi) * bob * 0.5F, -Math.abs(net.minecraft.util.Mth.cos(walkDistance * pi) * bob), 0.0F);
		m.rotateZ((float) Math.toRadians(net.minecraft.util.Mth.sin(walkDistance * pi) * bob * 3.0F));
		m.rotateX((float) Math.toRadians(Math.abs(net.minecraft.util.Mth.cos(walkDistance * pi - 0.2F) * bob) * 5.0F));
		m.invert();
		org.joml.Vector3f e = m.transformPosition(0.0F, 0.0F, 0.0F, new org.joml.Vector3f());
		out[0] = e.x();
		out[1] = e.y();
		out[2] = e.z();
		return Float.isFinite(out[0]) && Float.isFinite(out[1]) && Float.isFinite(out[2]);
	}

	public static boolean bobMovesEye(boolean bobView, boolean isPlayer, float bob) {
		return bobView && isPlayer && Math.abs(bob) > 1.0E-4F;
	}

	public static boolean viewKeepsCameraAtOrigin(float tx, float ty, float tz, float determinant) {
		return Math.abs(tx) + Math.abs(ty) + Math.abs(tz) <= 1.0E-3F && determinant > 0.0F;
	}

	public static boolean facesAway(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
		return facesAway(0.0F, 0.0F, 0.0F, x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3);
	}

	public static boolean facesAwayEye(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
		return facesAway(eyeX, eyeY, eyeZ, x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3);
	}

	public static boolean facesAway(float ex, float ey, float ez, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
		float ax = x2 - x0, ay = y2 - y0, az = z2 - z0;
		float bx = x3 - x1, by = y3 - y1, bz = z3 - z1;
		float cx = ay * bz - az * by;
		float cy = az * bx - ax * bz;
		float cz = ax * by - ay * bx;
		float sx = x0 + x1 + x2 + x3 - 4.0F * ex, sy = y0 + y1 + y2 + y3 - 4.0F * ey, sz = z0 + z1 + z2 + z3 - 4.0F * ez;
		float dot = cx * sx + cy * sy + cz * sz;
		if (!(dot > 0.0F)) return false;
		float cc = cx * cx + cy * cy + cz * cz;
		float ss = sx * sx + sy * sy + sz * sz;
		return dot * dot > EDGE_ON * EDGE_ON * cc * ss;
	}
}
