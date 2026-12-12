package com.afterburner.client.render;

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.joml.Matrix4f;

import java.util.List;

public interface Probe {
	default void mark(String label) {
	}

	default void chunksInView(List<SectionRenderDispatcher.RenderSection> sections, double camX, double camY, double camZ, Matrix4f projection,
			Matrix4f modelView) {
	}

	default void opaqueDrawn() {
	}

	default boolean timesScans() {
		return false;
	}

	default void offscreenScan(long nanos, int picked) {
	}

	default boolean busy() {
		return false;
	}

	static Probe get() {
		return Holder.probe;
	}

	static void set(Probe probe) {
		Holder.probe = probe;
	}

	final class Holder {
		private static Probe probe = new Probe() {
		};

		private Holder() {
		}
	}
}
