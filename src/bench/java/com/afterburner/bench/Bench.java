package com.afterburner.bench;

import com.afterburner.Afterburner;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

public class Bench implements ModInitializer {
	@Override
	public void onInitialize() {
		TickRecorder.register();
		RsTrace.register();
		BenchPlayer.register();
		ChunkCommand.init();
		CommandRegistrationCallback.EVENT.register(TickCommand::register);
		CommandRegistrationCallback.EVENT.register(ChunkCommand::register);
		CommandRegistrationCallback.EVENT.register(LightCommand::register);
		CommandRegistrationCallback.EVENT.register(BaseCommand::register);
		CommandRegistrationCallback.EVENT.register(ExplosionCommand::register);
		String commands = System.getProperty("afterburner.benchCommands");
		if (commands != null) {
			ServerLifecycleEvents.SERVER_STARTED.register(server -> {
				for (String command : commands.split(";")) {
					Afterburner.LOGGER.info("Bench command: {}", command.strip());
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command.strip());
				}
			});
		}
	}
}
