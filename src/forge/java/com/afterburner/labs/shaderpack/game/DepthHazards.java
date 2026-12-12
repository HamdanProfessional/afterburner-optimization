package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.PackLoader;
import java.util.List;
import org.jspecify.annotations.Nullable;

final class DepthHazards {
	private static final List<String> TERRAIN = List.of("gbuffers_terrain", "gbuffers_terrain_solid", "gbuffers_terrain_cutout", "gbuffers_textured_lit",
			"gbuffers_textured", "gbuffers_basic");
	private static final List<String> HAZARDS = List.of("gl_FragDepth", "gl_SampleMask", "gl_FragStencilRefARB");

	private DepthHazards() {
	}

	static @Nullable String find(PackLoader.Loaded pack) {
		for (String name : TERRAIN) {
			PackLoader.Program program = pack.get(name);
			if (program == null) continue;
			for (String hazard : HAZARDS) {
				if (program.fs().names().contains(hazard)) return name + " uses " + hazard;
			}
		}
		return null;
	}
}
