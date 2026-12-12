package com.afterburner;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.common.Mod;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(Afterburner.MOD_ID)
public final class Afterburner {
	public static final String MOD_ID = "afterburner";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public Afterburner() {
		LOGGER.info(Mobile.ACTIVE ? "Afterburner loaded (phone or tablet: mobile defaults)" : "Afterburner loaded");
		if (Features.NET_METER.enabled()) net.minecraftforge.event.RegisterCommandsEvent.BUS.addListener(event -> com.afterburner.network.NetCommand.register(event.getDispatcher()));
		if (Features.SLOW_LINKS.enabled()) {
			net.minecraftforge.event.RegisterCommandsEvent.BUS.addListener(event -> com.afterburner.network.SlowCommand.register(event.getDispatcher()));
			net.minecraftforge.event.server.ServerStartedEvent.BUS.addListener(event -> com.afterburner.network.SlowLinks.running(event.getServer()));
			net.minecraftforge.event.server.ServerStoppedEvent.BUS.addListener(event -> com.afterburner.network.SlowLinks.running(null));
			net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(event -> com.afterburner.network.SlowLinks.tick());
		}
		if (Platform.isClient()) com.afterburner.client.AfterburnerClient.init();
		if (Boolean.getBoolean("afterburner.mixinAudit")) {
			LOGGER.info("Mixin audit: applying every mixin");
			org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
			LOGGER.info("Mixin audit done");
		}
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
