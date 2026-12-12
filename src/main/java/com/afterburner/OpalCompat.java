package com.afterburner;

import java.util.Set;

public final class OpalCompat {
	public static final boolean PRESENT = Platform.isModLoaded("opal")
			|| OpalCompat.class.getClassLoader().getResource("opal.mixins.json") != null;

	private static final Set<String> GPU_SIDE = Set.of("compressedAtlas", "chunkBuffers", "buildCopies", "lazyShaders", "gpuIdleMemory",
			"spritePixelsFreed", "textureCap", "fastMipmaps", "parallelMipmaps", "fastGui");

	private static final Set<String> MIXINS = Set.of("PassDescriptorMixin", "PassRestartMixin", "MultiDrawMixin", "FpsTargetExtractMixin",
			"FpsTargetFogMixin", "FpsTargetCloudsMixin", "HudDepthLazyMixin");

	private OpalCompat() {
	}

	static boolean replaces(String key, Features.Group group) {
		return PRESENT && (group == Features.Group.RENDER || GPU_SIDE.contains(key));
	}

	public static boolean skips(String mixinSimpleName) {
		return PRESENT && MIXINS.contains(mixinSimpleName);
	}

	static void log() {
		StringBuilder keys = new StringBuilder();
		int n = 0;
		for (Features f : Features.values()) {
			if (replaces(f.key(), f.group())) {
				n++;
				if (keys.length() > 0) keys.append(", ");
				keys.append(f.key());
			}
		}
		Afterburner.LOGGER.info("[Afterburner] {} is installed and draws the game: {} drawing options stay off ({}); world, server, network and memory options stay on", name(), n, keys);
	}

	static String name() {
		String name = Platform.modName("opal");
		return name != null ? name : "Opal";
	}
}
