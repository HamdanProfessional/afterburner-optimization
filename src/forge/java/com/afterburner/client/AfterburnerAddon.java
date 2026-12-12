package com.afterburner.client;

import com.afterburner.client.gui.SettingsScreen;

public interface AfterburnerAddon {
	default void init() {
	}

	default boolean shaderPackActive() {
		return false;
	}

	default boolean packDepthTestable() {
		return false;
	}

	default boolean hiddenBlockEntitiesCastShadows() {
		return false;
	}

	default int farTerrainChunks() {
		return 0;
	}

	default void addSettings(SettingsScreen.Rows rows) {
	}
}
