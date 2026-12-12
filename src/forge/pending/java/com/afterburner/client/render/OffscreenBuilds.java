package com.afterburner.client.render;

import com.afterburner.client.perf.FpsTarget;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;

public final class OffscreenBuilds {
	private static final int QUEUE = 8;
	private static final int PER_FRAME = 8;
	private static final int IDLE_FRAMES = 20;
	private static final int SCAN_INTERVAL = 2;
	private static final Frustum EVERYWHERE = new Frustum(new Matrix4f(), new Matrix4f()) {
		@Override
		public boolean isVisible(AABB box) {
			return true;
		}
	};

	private static final ArrayList<SectionRenderDispatcher.RenderSection> REACHED = new ArrayList<>();
	private static final SectionRenderDispatcher.RenderSection[] PICKED = new SectionRenderDispatcher.RenderSection[PER_FRAME];
	private static final double[] PICKED_DISTANCE = new double[PER_FRAME];
	private static int picked, wait;
	private static int sinceScan = SCAN_INTERVAL;
	private static volatile int changes;
	private static int changesAtLastLook = -1;

	public static long built;

	private OffscreenBuilds() {
	}

	public static void changed() {
		changes++;
	}

	public static void schedule(SectionOcclusionGraph graph, SectionRenderDispatcher dispatcher, ClientLevel level, Vec3 camera) {
		if (wait > 0) {
			wait--;
			return;
		}
		if (changes == changesAtLastLook) return;
		if (++sinceScan < SCAN_INTERVAL) return;
		if (dispatcher.getToBatchCount() >= QUEUE) return;
		sinceScan = 0;
		int changesAtStart = changes;
		picked = 0;
		boolean timed = Probe.get().timesScans();
		long start = timed ? System.nanoTime() : 0;
		LevelLightEngine light = level.getLightEngine();
		int cameraX = SectionPos.posToSectionCoord(camera.x), cameraZ = SectionPos.posToSectionCoord(camera.z);
		graph.addSectionsInFrustum(EVERYWHERE, REACHED);
		for (int i = 0, n = REACHED.size(); i < n; i++) {
			SectionRenderDispatcher.RenderSection section = REACHED.get(i);
			if (section.getCompiled() != SectionRenderDispatcher.CompiledSection.UNCOMPILED || !section.isDirty()) continue;
			BlockPos origin = section.getOrigin();
			if (!FpsTarget.drawn(cameraX, cameraZ, origin.getX() >> 4, origin.getZ() >> 4)) continue;
			double dx = origin.getX() + 8 - camera.x, dy = origin.getY() + 8 - camera.y, dz = origin.getZ() + 8 - camera.z;
			double distance = dx * dx + dy * dy + dz * dz;
			if (picked == PER_FRAME && distance >= PICKED_DISTANCE[PER_FRAME - 1]) continue;
			if (!light.lightOnInSection(SectionPos.of(origin))) continue;
			pick(section, distance);
		}
		REACHED.clear();
		if (timed) Probe.get().offscreenScan(System.nanoTime() - start, picked);
		if (picked == 0) {
			changesAtLastLook = changesAtStart;
			wait = IDLE_FRAMES;
			return;
		}
		RenderRegionCache cache = new RenderRegionCache();
		for (int i = 0; i < picked; i++) {
			SectionRenderDispatcher.RenderSection section = PICKED[i];
			PICKED[i] = null;
			if (!section.isDirty()) continue;
			section.rebuildSectionAsync(dispatcher, cache);
			section.setNotDirty();
			built++;
		}
	}

	private static void pick(SectionRenderDispatcher.RenderSection section, double distance) {
		int at = picked < PER_FRAME ? picked++ : PER_FRAME - 1;
		while (at > 0 && PICKED_DISTANCE[at - 1] > distance) {
			PICKED[at] = PICKED[at - 1];
			PICKED_DISTANCE[at] = PICKED_DISTANCE[at - 1];
			at--;
		}
		PICKED[at] = section;
		PICKED_DISTANCE[at] = distance;
	}
}
