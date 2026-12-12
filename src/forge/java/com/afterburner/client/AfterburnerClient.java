package com.afterburner.client;

import com.afterburner.Features;
import com.afterburner.client.memory.MemoryTrim;

public final class AfterburnerClient {
	private AfterburnerClient() {
	}

	public static void init() {
		if (Features.MEMORY_TRIM.enabled()) MemoryTrim.init();
		if (Features.CHUNK_LINK.enabled()) com.afterburner.client.network.ChunkLinkClient.init();
		Addons.init();
	}
}
