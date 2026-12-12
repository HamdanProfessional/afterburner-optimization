package com.afterburner.client.memory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.resources.Identifier;

public final class PanoramaIdle {
	private static final Identifier PANORAMA = Identifier.withDefaultNamespace("textures/gui/title/background/panorama");
	private static final int IDLE_FRAMES = 120;
	private static boolean released;
	private static boolean drawn;
	private static int idleFrames;

	private PanoramaIdle() {
	}

	public static void beforeDraw(Identifier location) {
		if (!PANORAMA.equals(location)) return;
		drawn = true;
		idleFrames = 0;
		if (released) {
			Minecraft mc = Minecraft.getInstance();
			mc.getTextureManager().registerAndLoad(location, new CubeMapTexture(location));
			released = false;
		}
	}

	public static void frame() {
		Minecraft mc = Minecraft.getInstance();
		boolean wasDrawn = drawn;
		drawn = false;
		if (mc == null || mc.getTextureManager() == null || wasDrawn) return;
		if (released || mc.level == null || mc.getOverlay() != null) {
			idleFrames = 0;
			return;
		}
		if (++idleFrames >= IDLE_FRAMES) {
			mc.getTextureManager().release(PANORAMA);
			released = true;
		}
	}
}
