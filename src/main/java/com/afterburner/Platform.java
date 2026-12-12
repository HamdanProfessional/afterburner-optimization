package com.afterburner;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

public final class Platform {
	private Platform() {
	}

	public static Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	public static Path gameDir() {
		return FabricLoader.getInstance().getGameDir();
	}

	public static boolean isModLoaded(String modId) {
		return FabricLoader.getInstance().isModLoaded(modId);
	}

	public static String modName(String modId) {
		return FabricLoader.getInstance().getModContainer(modId).map(c -> c.getMetadata().getName()).orElse(null);
	}

	public static boolean isClient() {
		return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
	}

	public static <T> List<T> services(Class<T> type) {
		List<T> found = new ArrayList<>();
		for (T service : ServiceLoader.load(type, Platform.class.getClassLoader())) found.add(service);
		return found;
	}
}
