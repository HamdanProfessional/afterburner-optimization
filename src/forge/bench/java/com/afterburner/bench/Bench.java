package com.afterburner.bench;

import com.afterburner.Afterburner;
import com.afterburner.Platform;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.fml.common.Mod;

@Mod("afterburner_bench")
public final class Bench {
	public Bench() {
		if (Boolean.getBoolean("afterburner.gametests")) net.minecraft.SharedConstants.IS_RUNNING_IN_IDE = true;
		TickRecorder.register();
		BenchPlayer.register();
		ChunkCommand.init();
		NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
			TickCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			ChunkCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			LightCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			BaseCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			ExplosionCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			FarLandCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
		});
		String commands = System.getProperty("afterburner.benchCommands");
		if (commands != null) {
			NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
				for (String command : commands.split(";")) {
					Afterburner.LOGGER.info("Bench command: {}", command.strip());
					event.getServer().getCommands().performPrefixedCommand(event.getServer().createCommandSourceStack(), command.strip());
				}
			});
		}
		String script = System.getProperty("afterburner.benchScript");
		String stopAfter = System.getProperty("afterburner.stopAfter");
		if (script != null || stopAfter != null) {
			NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
				var server = event.getServer();
				Thread runner = new Thread(() -> {
					try {
						if (script != null) {
							for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of(script))) {
								String command = line.strip();
								if (command.isEmpty() || command.startsWith("#")) continue;
								if (command.startsWith("wait ")) {
									Thread.sleep(Long.parseLong(command.substring(5).strip()) * 1000L);
									continue;
								}
								Afterburner.LOGGER.info("Bench script: {}", command);
								server.executeBlocking(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
							}
						}
						if (stopAfter != null) {
							Thread.sleep(Long.parseLong(stopAfter.strip()) * 1000L);
							Afterburner.LOGGER.info("Bench script: stopping the server");
							server.halt(false);
						}
					} catch (Exception e) {
						Afterburner.LOGGER.error("Bench script failed", e);
					}
				}, "Afterburner bench script");
				runner.setDaemon(true);
				runner.start();
			});
		}
		if (Boolean.getBoolean("afterburner.mixinAudit")) {
			NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> MixinAudit.run());
		}
		if (Platform.isClient()) com.afterburner.bench.client.BenchClient.init();
	}
}
