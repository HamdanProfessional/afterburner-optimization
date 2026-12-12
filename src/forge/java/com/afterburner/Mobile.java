package com.afterburner;

import java.nio.file.Files;
import java.nio.file.Path;

public final class Mobile {
	public static final boolean ACTIVE = detect();

	private Mobile() {
	}

	private static boolean detect() {
		String flag = System.getProperty("afterburner.mobile");
		if (flag != null) return !"false".equalsIgnoreCase(flag.strip());
		for (String name : new String[] {"ANDROID_ROOT", "ANDROID_DATA", "POJAV_RENDERER", "POJAV_NATIVEDIR"}) {
			if (System.getenv(name) != null) return true;
		}
		try {
			return Files.exists(Path.of("/system/build.prop"));
		} catch (RuntimeException e) {
			return false;
		}
	}
}
