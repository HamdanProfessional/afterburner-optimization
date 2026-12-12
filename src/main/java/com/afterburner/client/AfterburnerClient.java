package com.afterburner.client;

import com.afterburner.Features;
import com.afterburner.client.gui.SettingsScreen;
import com.afterburner.client.memory.MemoryTrim;
import com.afterburner.labs.LabsClient;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

public final class AfterburnerClient {
	private AfterburnerClient() {
	}

	public static void init(IEventBus modBus, ModContainer container) {
		container.registerExtensionPoint(IConfigScreenFactory.class,
				(mod, parent) -> new SettingsScreen(parent, Minecraft.getInstance().options));
		if (Features.MEMORY_TRIM.enabled()) MemoryTrim.init();
		com.afterburner.client.network.ChunkLinkClient.init();
		LabsClient.init(modBus);
		if (Features.GPU_HINT.enabled()) GpuChoice.probe();
	}
}
