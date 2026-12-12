package com.afterburner.client;

import com.afterburner.Features;
import com.afterburner.client.gui.SettingsScreen;
import net.fabricmc.loader.api.FabricLoader;

import java.util.List;

public final class Addons {
	private static final List<AfterburnerAddon> ALL = List.copyOf(FabricLoader.getInstance().getEntrypoints("afterburner", AfterburnerAddon.class));

	private Addons() {
	}

	public static boolean shaderPackActive() {
		for (AfterburnerAddon addon : ALL) {
			if (addon.shaderPackActive()) return true;
		}
		return false;
	}

	public static boolean occlusionUsable() {
		boolean pack = false;
		for (AfterburnerAddon addon : ALL) {
			if (!addon.shaderPackActive()) continue;
			pack = true;
			if (!addon.packDepthTestable()) return false;
		}
		return !pack || Features.PACK_OCCLUSION.active();
	}

	public static boolean hiddenBlockEntitiesCastShadows() {
		for (AfterburnerAddon addon : ALL) {
			if (addon.hiddenBlockEntitiesCastShadows()) return true;
		}
		return false;
	}

	public static int farTerrainChunks() {
		int chunks = 0;
		for (AfterburnerAddon addon : ALL) chunks = Math.max(chunks, addon.farTerrainChunks());
		return chunks;
	}

	public static void addSettings(SettingsScreen.Rows rows) {
		for (AfterburnerAddon addon : ALL) addon.addSettings(rows);
	}
}
