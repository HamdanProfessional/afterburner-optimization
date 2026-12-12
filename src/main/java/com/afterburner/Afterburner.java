package com.afterburner;

import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(Afterburner.MOD_ID)
public final class Afterburner {
	public static final String MOD_ID = "afterburner";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static volatile net.minecraft.server.MinecraftServer testServer;

	public Afterburner(IEventBus modBus, ModContainer container) {
		LOGGER.info(Mobile.ACTIVE ? "Afterburner loaded (phone or tablet: mobile defaults)" : "Afterburner loaded");
		JvmHints.log();
		if (OpalCompat.PRESENT) OpalCompat.log();
		if (Features.NET_METER.enabled()) NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> com.afterburner.network.NetCommand.register(event.getDispatcher()));
		boolean checkHeightmaps = Boolean.getBoolean("afterburner.checkHeightmaps") && Features.LINK_HEIGHTMAPS.enabled();
		if (checkHeightmaps || com.afterburner.spawn.SpawnLists.PROBE) {
			NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> testServer = event.getServer());
			NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> testServer = null);
			NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
				net.minecraft.server.MinecraftServer server = testServer;
				if (server == null) return;
				if (checkHeightmaps) com.afterburner.network.HeightmapCheck.tick(server);
				if (com.afterburner.spawn.SpawnLists.PROBE) com.afterburner.spawn.SpawnLists.probe(server);
			});
		}
		if (Features.SLOW_LINKS.enabled()) {
			NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> com.afterburner.network.SlowCommand.register(event.getDispatcher()));
			NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> com.afterburner.network.SlowLinks.running(event.getServer()));
			NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> com.afterburner.network.SlowLinks.running(null));
			NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> com.afterburner.network.SlowLinks.tick());
		}
		if (Boolean.getBoolean("afterburner.mixinAudit")) {
			NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
				LOGGER.info("Mixin audit: applying every mixin");
				org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
				LOGGER.info("Mixin audit done");
			});
		}
		if (Platform.isClient()) com.afterburner.client.AfterburnerClient.init(modBus, container);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
