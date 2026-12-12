package com.afterburner.bench.client;

import net.fabricmc.api.ClientModInitializer;

public class BenchClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		AutoBench.init();
	}
}
