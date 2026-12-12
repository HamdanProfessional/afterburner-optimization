package com.afterburner.client;

import com.afterburner.Features;
import com.afterburner.client.memory.MemoryTrim;
import com.afterburner.client.gui.SettingsScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class AfterburnerClient {
	private AfterburnerClient() {
	}

	private static final KeyMapping OPEN_SETTINGS = new KeyMapping("key.afterburner.settings", InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_RIGHT_BRACKET, KeyMapping.Category.MISC);

	public static void init(IEventBus modBus, ModContainer container) {
		container.registerExtensionPoint(IConfigScreenFactory.class,
				(mod, parent) -> new SettingsScreen(parent, Minecraft.getInstance().options));
		modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(OPEN_SETTINGS));
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
			Minecraft minecraft = Minecraft.getInstance();
			while (OPEN_SETTINGS.consumeClick()) {
				if (minecraft.screen == null) minecraft.setScreen(new SettingsScreen(null, minecraft.options));
			}
		});
		if (Features.MEMORY_TRIM.enabled()) MemoryTrim.init();
		com.afterburner.client.network.ChunkLinkClient.init();
		Addons.init();
		if (Features.GPU_HINT.enabled()) GpuChoice.probe();
	}
}
