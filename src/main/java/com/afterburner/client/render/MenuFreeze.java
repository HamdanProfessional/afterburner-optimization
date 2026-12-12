package com.afterburner.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import org.jspecify.annotations.Nullable;

public final class MenuFreeze {
	private static final long REFRESH_NANOS = Long.getLong("afterburner.menuFreezeRefreshMs", 1000L) * 1_000_000L;
	private static final int USAGE = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING;

	public static final MenuFreezeRule RULE = new MenuFreezeRule(REFRESH_NANOS);
	private static @Nullable GpuTexture picture;
	private static boolean failed;

	private MenuFreeze() {
	}

	public static boolean failed() {
		return failed;
	}

	public static boolean capture(RenderTarget main) {
		GpuTexture color = main.getColorTexture();
		if (color == null || failed) return false;
		try {
			int w = color.getWidth(0), h = color.getHeight(0);
			if (picture == null || picture.getWidth(0) != w || picture.getHeight(0) != h || picture.getFormat() != color.getFormat()) {
				release();
				picture = RenderSystem.getDevice().createTexture("Afterburner menu freeze", USAGE, color.getFormat(), w, h, 1, 1);
			}
			RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(color, picture, 0, 0, 0, 0, 0, w, h);
			return true;
		} catch (RuntimeException e) {
			fail(e);
			return false;
		}
	}

	public static boolean restore(RenderTarget main) {
		GpuTexture color = main.getColorTexture();
		GpuTexture kept = picture;
		if (color == null || kept == null || failed) return false;
		try {
			int w = color.getWidth(0), h = color.getHeight(0);
			if (kept.getWidth(0) != w || kept.getHeight(0) != h || kept.getFormat() != color.getFormat()) return false;
			RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(kept, color, 0, 0, 0, 0, 0, w, h);
			return true;
		} catch (RuntimeException e) {
			fail(e);
			return false;
		}
	}

	public static void release() {
		GpuTexture p = picture;
		picture = null;
		if (p != null) p.close();
	}

	private static void fail(RuntimeException e) {
		failed = true;
		RULE.invalidate();
		release();
		com.mojang.logging.LogUtils.getLogger().warn("Afterburner: menu freeze turned off for this session", e);
	}
}
