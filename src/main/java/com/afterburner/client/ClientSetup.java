package com.afterburner.client;

import com.afterburner.Features;
import net.minecraftforge.common.MinecraftForge;

public final class ClientSetup {
	private ClientSetup() {
	}

	public static void preInit() {
		if (Features.MEMORY_TRIM.enabled()) {
			MemoryTrim trim = MemoryTrim.create();
			if (trim != null) MinecraftForge.EVENT_BUS.register(trim);
		}
	}
}
