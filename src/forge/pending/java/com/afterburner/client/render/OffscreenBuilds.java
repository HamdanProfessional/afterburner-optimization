package com.afterburner.client.render;

import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

public final class OffscreenBuilds {
	private static final int QUEUE = 8;
	private static final int PER_FRAME = 8;
	private static final int IDLE_FRAMES = 20;
	private static final Frustum EVERYWHERE = new Frustum(new Matrix4f(), new Matrix4f()) {
		@Override
		public int cubeInFrustum(BoundingBox box) {
			return FrustumIntersection.INSIDE;
		}

		@Override
		public boolean isVisible(AABB box) {
			return true;
		}
	};

	private static final SectionRenderDispatcher.RenderSection[] PICKED = new SectionRenderDispatcher.RenderSection[PER_FRAME];
	private static final double[] PICKED_DISTANCE = new double[PER_FRAME];
	private static int picked, wait;
	private static volatile int changes;
	private static int changesAtLastLook = -1;

	public static long built;

	private OffscreenBuilds() {
	}

	public static void changed() {
		changes++;
	}

	public static void schedule(LevelRenderer renderer, ClientLevel level, SectionUpdateTracker tracker, Vec3 camera) {
		if (wait > 0) {
			wait--;
			return;
		}
		if (changes == changesAtLastLook) return;
		SectionRenderDispatcher dispatcher = renderer.sectionRenderDispatcher();
		if (dispatcher == null || dispatcher.getCompileQueueSize() >= QUEUE) return;
		int changesAtStart = changes;
		picked = 0;
		boolean timed = Probe.get().timesScans();
		long start = timed ? System.nanoTime() : 0;
		renderer.sectionOcclusionGraph().getOctree().visitNodes((node, fullyVisible, depth, isClose) -> {
			SectionRenderDispatcher.RenderSection section = node.getSection();
			if (section == null || section.sectionMesh.get() != CompiledSectionMesh.UNCOMPILED) return;
			SectionUpdateTracker.SectionDirtyState dirty = tracker.getDirtyState(section.getSectionNode());
			if (dirty == null || !dirty.isDirty()) return;
			BlockPos origin = section.getRenderOrigin();
			double dx = origin.getX() + 8 - camera.x, dy = origin.getY() + 8 - camera.y, dz = origin.getZ() + 8 - camera.z;
			double distance = dx * dx + dy * dy + dz * dz;
			if (picked == PER_FRAME && distance >= PICKED_DISTANCE[PER_FRAME - 1]) return;
			if (!tracker.hasAllNeighbors(level, section.getSectionNode())) return;
			pick(section, distance);
		}, EVERYWHERE, 0);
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
			SectionUpdateTracker.SectionDirtyState dirty = tracker.getDirtyState(section.getSectionNode());
			if (dirty == null || !dirty.isDirty()) continue;
			section.compileAsync(cache.createRegion(level, section.getSectionNode()));
			dirty.setNotDirty();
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
