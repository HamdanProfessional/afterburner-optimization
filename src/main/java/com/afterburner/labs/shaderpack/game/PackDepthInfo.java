package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.PackLoader;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PackDepthInfo {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");

	private static PackLoader.@Nullable Loaded checked;
	private static boolean testable;

	private PackDepthInfo() {
	}

	public static boolean testable() {
		PackLoader.Loaded pack = Shaderpacks.loaded();
		if (pack == null) return false;
		if (pack != checked) {
			String why = DepthHazards.find(pack);
			testable = why == null;
			checked = pack;
			if (why != null) LOGGER.info("Occlusion culling stays off under shader pack {}: {}", pack.folder, why);
		}
		return testable;
	}
}
