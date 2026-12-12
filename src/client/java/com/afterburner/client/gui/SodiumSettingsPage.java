package com.afterburner.client.gui;

import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class SodiumSettingsPage implements ConfigEntryPoint {
	@Override
	public void registerConfigLate(ConfigBuilder builder) {
		builder.registerOwnModOptions().addPage(builder.createExternalPage()
				.setName(Component.translatable("afterburner.settings.title"))
				.setScreenConsumer(parent -> Minecraft.getInstance().gui.setScreen(new SettingsScreen(parent, Minecraft.getInstance().options))));
	}
}
