package com.afterburner;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(Afterburner.MOD_ID)
public final class Afterburner {
	public static final String MOD_ID = "afterburner";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static volatile net.minecraft.server.MinecraftServer testServer;

	public Afterburner() {
		LOGGER.info(Mobile.ACTIVE ? "Afterburner loaded (phone or tablet: mobile defaults)" : "Afterburner loaded");
		JvmHints.log();
		if (OpalCompat.PRESENT) OpalCompat.log();
		if (Boolean.getBoolean("afterburner.checkHeightmaps") && Features.LINK_HEIGHTMAPS.enabled()) {
			MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> testServer = event.getServer());
			MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> testServer = null);
			MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
				net.minecraft.server.MinecraftServer server = testServer;
				if (event.phase == TickEvent.Phase.END && server != null) com.afterburner.network.HeightmapCheck.tick(server);
			});
		}
		if (Boolean.getBoolean("afterburner.mixinAudit")) {
			LOGGER.info("Mixin audit: applying every mixin");
			org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
			LOGGER.info("Mixin audit done");
		}
		if (Features.NET_METER.enabled()) MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> com.afterburner.network.NetCommand.register(event.getDispatcher()));
		if (Features.SLOW_LINKS.enabled()) {
			MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> com.afterburner.network.SlowCommand.register(event.getDispatcher()));
			MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> com.afterburner.network.SlowLinks.running(event.getServer()));
			MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> com.afterburner.network.SlowLinks.running(null));
			MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
				if (event.phase == TickEvent.Phase.END) com.afterburner.network.SlowLinks.tick();
			});
		}
		if (Platform.isClient()) com.afterburner.client.AfterburnerClient.init();
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
