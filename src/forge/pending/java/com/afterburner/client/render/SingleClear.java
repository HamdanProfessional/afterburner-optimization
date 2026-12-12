package com.afterburner.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import org.jspecify.annotations.Nullable;

public final class SingleClear {
	private static @Nullable GpuTexture color;
	private static @Nullable GpuTexture depth;
	private static int colour;
	private static double clearDepth;

	private SingleClear() {
	}

	public static void defer(GpuTexture colorTexture, int clearColour, GpuTexture depthTexture, double depthValue) {
		color = colorTexture;
		colour = clearColour;
		depth = depthTexture;
		clearDepth = depthValue;
	}

	public static void covered(GpuTexture colorTexture, GpuTexture depthTexture) {
		if (color == colorTexture && depth == depthTexture) {
			color = null;
			depth = null;
		}
	}

	public static void drop() {
		color = null;
		depth = null;
	}

	public static void flush() {
		GpuTexture c = color, d = depth;
		color = null;
		depth = null;
		if (c == null || d == null || c.isClosed() || d.isClosed()) return;
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(c, colour, d, clearDepth);
	}
}
