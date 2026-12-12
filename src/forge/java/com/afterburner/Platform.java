package com.afterburner;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

public final class Platform {
	private Platform() {
	}

	public static Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	public static Path gameDir() {
		return FMLPaths.GAMEDIR.get();
	}

	public static boolean isModLoaded(String modId) {
		return modFile(modId) != null;
	}

	public static String modName(String modId) {
		ModFileInfo file = modFile(modId);
		if (file == null) return null;
		for (IModInfo mod : file.getMods()) {
			if (mod.getModId().equals(modId)) return mod.getDisplayName();
		}
		return modId;
	}

	private static ModFileInfo modFile(String modId) {
		try {
			return LoadingModList.getModFileById(modId);
		} catch (RuntimeException e) {
			return null;
		}
	}

	public static boolean isClient() {
		return FMLEnvironment.dist == Dist.CLIENT;
	}

	public static <T> List<T> services(Class<T> type) {
		List<T> found = new ArrayList<>();
		for (T service : ServiceLoader.load(type, Platform.class.getClassLoader())) found.add(service);
		return found;
	}
}
