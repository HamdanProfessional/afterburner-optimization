package com.afterburner.labs;

import net.fabricmc.loader.api.FabricLoader;

import java.util.stream.Stream;

public final class LabsFeatures {
	public static final boolean FAR_TERRAIN = !Boolean.getBoolean("afterburner.disable")
			&& !"false".equalsIgnoreCase(System.getProperty("afterburner.farTerrain"))
			&& Stream.of("voxy", "distanthorizons", "sodium", "opal").noneMatch(FabricLoader.getInstance()::isModLoaded);

	public static final boolean SHADERS = !Boolean.getBoolean("afterburner.disable")
			&& Stream.of("sodium", "iris", "oculus", "opal").noneMatch(FabricLoader.getInstance()::isModLoaded);

	private LabsFeatures() {
	}
}
