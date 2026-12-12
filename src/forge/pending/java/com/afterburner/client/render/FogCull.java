package com.afterburner.client.render;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.afterburner.client.mixin.render.ReFogRendererAccessor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public final class FogCull {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkFogCull");
	public static final boolean SKY_TOO = Boolean.getBoolean("afterburner.fogCullSky");
	public static final double LEAD = 24.0;
	public static final double MOVED = 4.0;
	public static final double PAD = 1.0;
	private static final int SAMPLES = 96;

	private static boolean on;
	private static double cutSph = Double.POSITIVE_INFINITY, cutCyl = Double.POSITIVE_INFINITY;
	private static float envStart, envEnd, rdStart, rdEnd, fogAlpha;
	private static boolean fogSeen;
	private static double camX, camY, camZ;
	private static boolean appliedOn;
	private static double appliedSph, appliedCyl, appliedX, appliedY, appliedZ;

	private static long passes, lastSeen, lastCut, totalCut;
	private static long checked, wrong, wrongLater;
	private static final List<SectionRenderDispatcher.RenderSection> CUT = new ArrayList<>();
	private static final SplittableRandom RANDOM = new SplittableRandom(0x5eed);

	private FogCull() {
	}

	public static void fogSet(float alpha, float environmentalStart, float environmentalEnd, float renderDistanceStart, float renderDistanceEnd) {
		fogAlpha = alpha;
		envStart = environmentalStart;
		envEnd = environmentalEnd;
		rdStart = renderDistanceStart;
		rdEnd = renderDistanceEnd;
		fogSeen = true;
	}

	public static boolean prepare(Camera camera, @Nullable ClientLevel level) {
		boolean now = decide(camera, level);
		boolean again = now != appliedOn;
		if (now) {
			Vec3 pos = camera.position();
			camX = pos.x;
			camY = pos.y;
			camZ = pos.z;
			again |= Math.abs(cutSph - appliedSph) > 1.0 || Math.abs(cutCyl - appliedCyl) > 1.0
					|| (camX - appliedX) * (camX - appliedX) + (camY - appliedY) * (camY - appliedY) + (camZ - appliedZ) * (camZ - appliedZ) > MOVED * MOVED;
			if (!again && CHECK) retry();
		}
		on = now;
		return again;
	}

	private static boolean decide(Camera camera, @Nullable ClientLevel level) {
		if (level == null || MixinFailures.failed(Features.FOG_SECTION_CULL) || !Features.FOG_SECTION_CULL.active()) return false;
		Minecraft mc = Minecraft.getInstance();
		if (mc.levelRenderer.getCapturedFrustum() != null || mc.gameRenderer.isPanoramicMode() || !ReFogRendererAccessor.afterburner$fogEnabled() || Addons.shaderPackActive()) return false;
		if (!fogSeen || fogAlpha != 1.0F) return false;
		if (!SKY_TOO && skyDrawn(camera, level)) return false;
		cutSph = FogCullMath.cutoff(envStart, envEnd);
		cutCyl = FogCullMath.cutoff(rdStart, rdEnd);
		return cutSph != Double.POSITIVE_INFINITY || cutCyl != Double.POSITIVE_INFINITY;
	}

	private static boolean skyDrawn(Camera camera, ClientLevel level) {
		FogType type = camera.getFluidInCamera();
		boolean effect = camera.entity() instanceof LivingEntity living && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS));
		return type != FogType.POWDER_SNOW && type != FogType.LAVA && !effect
				&& level.dimensionType().skybox() != DimensionType.Skybox.NONE
				&& !Minecraft.getInstance().gui.getBossOverlay().shouldCreateWorldFog();
	}

	public static void filter(ObjectArrayList<SectionRenderDispatcher.RenderSection> list, boolean main) {
		if (!on) {
			if (main) {
				appliedOn = false;
				lastSeen = lastCut = 0;
				CUT.clear();
			}
			return;
		}
		if (main) {
			appliedOn = true;
			appliedSph = cutSph;
			appliedCyl = cutCyl;
			appliedX = camX;
			appliedY = camY;
			appliedZ = camZ;
			CUT.clear();
		}
		Object[] a = list.elements();
		int n = list.size(), m = 0;
		for (int i = 0; i < n; i++) {
			SectionRenderDispatcher.RenderSection section = (SectionRenderDispatcher.RenderSection) a[i];
			if (hidden(section.getRenderOrigin())) {
				if (main && CHECK) {
					CUT.add(section);
					tryPoints(section.getRenderOrigin(), false);
				}
			} else {
				a[m++] = section;
			}
		}
		if (main) {
			passes++;
			lastSeen = n;
			lastCut = n - m;
			totalCut += lastCut;
			if (CHECK && passes % 512 == 0) Afterburner.LOGGER.info(summary());
		}
		for (int i = m; i < n; i++) a[i] = null;
		list.size(m);
	}

	private static boolean hidden(BlockPos origin) {
		double x0 = origin.getX() - camX - PAD, y0 = origin.getY() - camY - PAD, z0 = origin.getZ() - camZ - PAD;
		return FogCullMath.fullyFogged(x0, y0, z0, x0 + 16 + 2 * PAD, y0 + 16 + 2 * PAD, z0 + 16 + 2 * PAD, cutSph, cutCyl, LEAD);
	}

	private static void retry() {
		for (SectionRenderDispatcher.RenderSection section : CUT) tryPoints(section.getRenderOrigin(), true);
	}

	private static void tryPoints(BlockPos origin, boolean later) {
		if (!later) checked++;
		for (int i = 0; i < SAMPLES; i++) {
			double lx = i < 8 ? (i & 1) * 16.0 : RANDOM.nextDouble(16.0);
			double ly = i < 8 ? (i >> 1 & 1) * 16.0 : RANDOM.nextDouble(16.0);
			double lz = i < 8 ? (i >> 2 & 1) * 16.0 : RANDOM.nextDouble(16.0);
			float x = (float) (origin.getX() + lx - camX), y = (float) (origin.getY() + ly - camY), z = (float) (origin.getZ() + lz - camZ);
			float fog = FogCullMath.total(FogCullMath.sphericalDistance(x, y, z), FogCullMath.cylindricalDistance(x, y, z), envStart, envEnd, rdStart, rdEnd);
			if (fog < 1.0F) {
				if (later) wrongLater++;
				if (++wrong <= 20) {
					Afterburner.LOGGER.error("Fog cull check failed{}: section at {} left out, but its point ({}, {}, {}) from the camera has fog {} (ends {} / {}, {} / {})",
							later ? " (a later frame)" : "", origin, x, y, z, fog, envStart, envEnd, rdStart, rdEnd);
				}
				return;
			}
		}
	}

	public static void reset() {
		passes = lastSeen = lastCut = totalCut = checked = wrong = wrongLater = 0;
	}

	public static String summary() {
		String line = "Fog cull: " + String.format("%,d", passes) + " passes, " + String.format("%,d", lastCut) + " of " + String.format("%,d", lastSeen)
				+ " sections left out in the last, " + String.format("%,d", totalCut) + " in all";
		if (CHECK) line += "; check: " + String.format("%,d", checked) + " sections tried, " + wrong + " wrong (" + wrongLater + " on later frames)";
		return line;
	}
}
