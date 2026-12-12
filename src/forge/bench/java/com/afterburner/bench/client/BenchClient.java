package com.afterburner.bench.client;

import com.afterburner.client.render.Probe;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class BenchClient {
	private BenchClient() {
	}

	public static void init() {
		NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> BenchCommand.register(event.getDispatcher()));
		AutoBench.init();
		Probe.set(new BenchProbe());
	}
}
