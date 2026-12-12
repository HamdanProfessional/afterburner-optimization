package com.afterburner.client.render;

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.Camera;

import java.util.List;

public interface Probe {
	default void mark(String label) {
	}

	default void chunksInView(List<SectionRenderDispatcher.RenderSection> sections, Camera camera) {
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
