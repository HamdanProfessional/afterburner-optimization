package com.afterburner.labs;

import com.afterburner.Platform;

import java.util.stream.Stream;

public final class LabsFeatures {
	public static final boolean FAR_TERRAIN = !Boolean.getBoolean("afterburner.disable")
			&& !"false".equalsIgnoreCase(System.getProperty("afterburner.farTerrain"))
			&& Stream.of("voxy", "distanthorizons", "sodium", "embeddium").noneMatch(Platform::isModLoaded);

	public static final boolean SHADERS = !Boolean.getBoolean("afterburner.disable")
			&& !"false".equalsIgnoreCase(System.getProperty("afterburner.shaders"))
			&& Stream.of("sodium", "embeddium", "iris", "oculus").noneMatch(Platform::isModLoaded);

	private LabsFeatures() {
	}
}
