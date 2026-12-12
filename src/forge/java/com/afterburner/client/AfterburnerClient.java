package com.afterburner.client;

import com.afterburner.Features;
import com.afterburner.client.memory.MemoryTrim;

public final class AfterburnerClient {
	private AfterburnerClient() {
	}

	public static void init() {
		if (Features.MEMORY_TRIM.enabled()) MemoryTrim.init();
		com.afterburner.client.network.ChunkLinkClient.init();
		Addons.init();
		if (Features.GPU_HINT.enabled()) GpuChoice.probe();
	}
}
