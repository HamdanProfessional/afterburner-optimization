package com.afterburner.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import com.afterburner.client.mixin.particle.OcclusionGraphAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

public final class ParticleCulling {
	public static int lightEpoch;

	private static int frame, markedFrame = -1;
	private static boolean anyVisible;
	private static final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

	private ParticleCulling() {
	}

	public static void beginFrame() {
		frame++;
	}

	public static boolean hidden(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		LevelRenderer renderer = Minecraft.getInstance().levelRenderer;
		ViewArea area = renderer.viewArea();
		if (area == null) return false;
		if (markedFrame != frame) {
			markedFrame = frame;
			anyVisible = !renderer.visibleSections().isEmpty();
			for (SectionRenderDispatcher.RenderSection section : renderer.visibleSections()) ((SeenSection) section).afterburner$setSeen(frame);
		}
		if (!anyVisible) return false;
		int x0 = Mth.floor(minX) >> 4, y0 = Mth.floor(minY) >> 4, z0 = Mth.floor(minZ) >> 4;
		int x1 = Mth.floor(maxX) >> 4, y1 = Mth.floor(maxY) >> 4, z1 = Mth.floor(maxZ) >> 4;
		if (x1 - x0 > 1 || y1 - y0 > 1 || z1 - z0 > 1) return false;
		OcclusionGraphAccessor graph = (OcclusionGraphAccessor) renderer.sectionOcclusionGraph();
		for (int sx = x0; sx <= x1; sx++) {
			for (int sy = y0; sy <= y1; sy++) {
				for (int sz = z0; sz <= z1; sz++) {
					SectionRenderDispatcher.RenderSection section = area.getRenderSectionAt(cursor.set(sx << 4, sy << 4, sz << 4));
					if (section == null || ((SeenSection) section).afterburner$seen() == frame) return false;
					if (graph.afterburner$emptySections().contains(SectionPos.asLong(sx, sy, sz))
							|| !graph.afterburner$loadedChunks().contains(ChunkPos.asLong(sx, sz))) {
						return false;
					}
				}
			}
		}
		return true;
	}

	public interface SeenSection {
		int afterburner$seen();

		void afterburner$setSeen(int frame);
	}
}
