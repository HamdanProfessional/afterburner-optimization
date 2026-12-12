package com.afterburner.bench.client;

import com.afterburner.client.render.Probe;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;

public final class BenchClient {
	private BenchClient() {
	}

	public static void init() {
		RegisterClientCommandsEvent.BUS.addListener(event -> BenchCommand.register(event.getDispatcher(), event.getBuildContext()));
		AutoBench.init();
		StandardBench.init();
		Probe.set(new BenchProbe());
	}
}
