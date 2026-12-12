package com.afterburner.bench;

import com.afterburner.Afterburner;
import com.afterburner.Platform;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.common.Mod;

@Mod("afterburner_bench")
public final class Bench {
	public Bench() {
		TickRecorder.register();
		BenchPlayer.register();
		ChunkCommand.init();
		MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
			TickCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			ChunkCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			LightCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			BaseCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			ExplosionCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			registerIfPresent("com.afterburner.bench.FarLandCommand", event);
		});
		String commands = System.getProperty("afterburner.benchCommands");
		if (commands != null) {
			MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
				for (String command : commands.split(";")) {
					Afterburner.LOGGER.info("Bench command: {}", command.strip());
					event.getServer().getCommands().performPrefixedCommand(event.getServer().createCommandSourceStack(), command.strip());
				}
			});
		}
		if (Platform.isClient()) com.afterburner.bench.client.BenchClient.init();
	}

	private static void registerIfPresent(String className, RegisterCommandsEvent event) {
		try {
			Class.forName(className).getMethod("register", com.mojang.brigadier.CommandDispatcher.class, net.minecraft.commands.CommandBuildContext.class,
					net.minecraft.commands.Commands.CommandSelection.class).invoke(null, event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
		} catch (ClassNotFoundException e) {
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Couldn't register " + className, e);
		}
	}
}
