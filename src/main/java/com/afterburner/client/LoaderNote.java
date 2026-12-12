package com.afterburner.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LoaderNote {
	private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner");
	private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(10000L);
	private static boolean checked;

	private LoaderNote() {
	}

	public static void toastOnce() {
		if (checked) return;
		checked = true;
		try {
			if (ModList.get().isLoaded("afterburner_loader") || !hasLegacyJars()) return;
		} catch (RuntimeException e) {
			return;
		}
		LOGGER.info("mods/legacy/ holds 1.21 mods, but Afterburner Loader is not installed: it is its own mod now (afterburner-loader on Modrinth)");
		SystemToast.add(Minecraft.getInstance().gui.toastManager(), TOAST, Component.translatable("afterburner.loader_note.title"),
				Component.translatable("afterburner.loader_note"));
	}

	private static boolean hasLegacyJars() {
		Path legacy = FMLPaths.MODSDIR.get().resolve("legacy");
		if (!Files.isDirectory(legacy)) return false;
		try (Stream<Path> files = Files.list(legacy)) {
			return files.anyMatch(path -> path.getFileName().toString().endsWith(".jar"));
		} catch (IOException | RuntimeException e) {
			return false;
		}
	}
}
