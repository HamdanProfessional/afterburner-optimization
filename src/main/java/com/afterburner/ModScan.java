package com.afterburner;

import java.io.File;
import java.io.IOException;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.launchwrapper.Launch;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class ModScan {
	private static final Logger LOGGER = LogManager.getLogger("Afterburner");
	private static final Map<String, String> MARKERS = new HashMap<>();

	static {
		MARKERS.put("optifine", "optifine/OptiFineForgeTweaker.class");
		MARKERS.put("betterfoliage", "mods/betterfoliage/BetterFoliage.class");
	}

	private static Set<String> found;

	private ModScan() {
	}

	public static synchronized boolean present(String mod) {
		if (found == null) found = scan();
		return found.contains(mod);
	}

	private static Set<String> scan() {
		Set<String> result = new HashSet<>();
		for (Map.Entry<String, String> e : MARKERS.entrySet()) {
			if (ModScan.class.getClassLoader().getResource(e.getValue()) != null) result.add(e.getKey());
		}
		File home = Launch.minecraftHome != null ? Launch.minecraftHome : new File(".");
		File mods = new File(home, "mods");
		scanDir(mods, result);
		scanDir(new File(mods, "1.12.2"), result);
		if (!result.isEmpty()) LOGGER.info("Afterburner steps aside where these do the same job: {}", result);
		return result;
	}

	private static void scanDir(File dir, Set<String> result) {
		File[] files = dir.listFiles();
		if (files == null) return;
		for (File f : files) {
			String name = f.getName().toLowerCase(java.util.Locale.ROOT);
			if (!f.isFile() || !(name.endsWith(".jar") || name.endsWith(".zip"))) continue;
			try (ZipFile zip = new ZipFile(f)) {
				for (Map.Entry<String, String> e : MARKERS.entrySet()) {
					if (zip.getEntry(e.getValue()) != null) result.add(e.getKey());
				}
			} catch (IOException e) {
				LOGGER.debug("Couldn't open {}", f, e);
			}
		}
	}
}
