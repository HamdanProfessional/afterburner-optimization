package com.afterburner.bench;

import com.afterburner.Afterburner;
import com.afterburner.Platform;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod("afterburner_bench")
public final class Bench {
	public Bench(FMLJavaModLoadingContext context) {
		TickRecorder.register();
		RsTrace.register();
		BenchPlayer.register();
		TrackingCommand.init();
		ChunkCommand.init(context.getModBusGroup());
		RegisterCommandsEvent.BUS.addListener(event -> {
			TickCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			ChunkCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			LightCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			BaseCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			ExplosionCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			FarLandCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			TerrainCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			PingCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
			TrackingCommand.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
		});
		String commands = System.getProperty("afterburner.benchCommands");
		if (commands != null) {
			ServerStartedEvent.BUS.addListener(event -> {
				for (String command : commands.split(";")) {
					Afterburner.LOGGER.info("Bench command: {}", command.strip());
					event.getServer().getCommands().performPrefixedCommand(event.getServer().createCommandSourceStack(), command.strip());
				}
			});
		}
		if (Platform.isClient()) com.afterburner.bench.client.BenchClient.init();
		if (Boolean.getBoolean("afterburner.mixinAudit")) {
			Afterburner.LOGGER.info("Mixin audit: applying every mixin");
			org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
			Afterburner.LOGGER.info("Mixin audit done");
		}
	}
}
