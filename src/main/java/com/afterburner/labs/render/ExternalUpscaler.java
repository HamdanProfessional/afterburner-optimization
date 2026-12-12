package com.afterburner.labs.render;

import com.afterburner.Platform;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;

public final class ExternalUpscaler {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final boolean INSTALLED = Platform.isModLoaded("purescale");
	private static @Nullable Method config, isActive;
	private static boolean looked, logged;

	private ExternalUpscaler() {
	}

	public static boolean active() {
		if (!INSTALLED) return false;
		boolean working = purescaleWorking();
		if (working && !logged) {
			logged = true;
			LOGGER.info("[Afterburner] Purescale is scaling the world, so Afterburner's own upscaling (setting and weak GPU preset) stays out of its way; turn Purescale off to use it");
		}
		return working;
	}

	private static boolean purescaleWorking() {
		try {
			if (!looked) {
				looked = true;
				Class<?> type = Class.forName("com.purescale.config.PurescaleConfig");
				config = type.getMethod("get");
				isActive = type.getMethod("isActive");
			}
			if (config == null || isActive == null) return true;
			return (Boolean) isActive.invoke(config.invoke(null));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			config = isActive = null;
			return true;
		}
	}
}
