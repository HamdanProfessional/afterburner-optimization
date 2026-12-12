package com.afterburner.client.render;

import com.afterburner.client.perf.FpsTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class WideSections {
	public static final boolean ENABLED = !"false".equals(System.getProperty("afterburner.wideSections"));
	private static final double MARGIN = Math.toRadians(15.0);
	private static final double MAX_HALF = Math.toRadians(85.0);
	private static final int BACK_OFF = 20;

	private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> sections = new ObjectArrayList<>();
	private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> nearby = new ObjectArrayList<>();
	private static volatile boolean graphChanged = true;
	private static boolean picked;
	private static int backOff;

	private WideSections() {
	}

	public static void graphChanged() {
		graphChanged = true;
	}

	static void invalidate() {
		picked = false;
	}

	static void backOff() {
		picked = false;
		backOff = BACK_OFF;
	}

	static @Nullable List<SectionRenderDispatcher.RenderSection> get(CameraRenderState state) {
		if (!ENABLED) return null;
		if (backOff > 0) {
			backOff--;
			return null;
		}
		if (!picked || graphChanged) pick(state);
		return sections;
	}

	static List<SectionRenderDispatcher.RenderSection> pick(CameraRenderState state) {
		graphChanged = false;
		picked = true;
		sections.clear();
		nearby.clear();
		Minecraft mc = Minecraft.getInstance();
		Camera camera = mc.gameRenderer.mainCamera();
		Window window = mc.getWindow();
		double halfY = Math.toRadians(Math.max(camera.getFov(), mc.options.fov().get().intValue())) / 2.0;
		double halfX = Math.atan((double) window.getWidth() / Math.max(1, window.getHeight()) * Math.tan(halfY));
		double wideY = Math.max(halfY, Math.min(halfY + MARGIN, MAX_HALF));
		double wideX = Math.max(halfX, Math.min(halfX + MARGIN, MAX_HALF));
		Matrix4f projection = new Matrix4f().perspective((float) (wideY * 2.0), (float) (Math.tan(wideX) / Math.tan(wideY)), 0.05F, state.depthFar,
				RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
		Frustum frustum = new Frustum(state.viewRotationMatrix, projection);
		frustum.prepare(state.pos.x, state.pos.y, state.pos.z);
		mc.levelRenderer.sectionOcclusionGraph().addSectionsInFrustum(frustum, sections, nearby);
		nearby.clear();
		FpsTarget.filter(sections, state.pos.x, state.pos.z);
		return sections;
	}
}
