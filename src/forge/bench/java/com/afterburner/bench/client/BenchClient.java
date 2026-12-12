package com.afterburner.bench.client;

import com.afterburner.client.render.Probe;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.common.MinecraftForge;

public final class BenchClient {
	private BenchClient() {
	}

	public static void init() {
		MinecraftForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> BenchCommand.register(event.getDispatcher()));
		AutoBench.init();
		Probe.set(new BenchProbe());
	}
}
