package com.afterburner;

import com.afterburner.network.NetCommand;
import com.afterburner.network.SlowCommand;
import com.afterburner.network.SlowLinks;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.resources.ResourceLocation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Afterburner implements ModInitializer {
	public static final String MOD_ID = "afterburner";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info(Mobile.ACTIVE ? "Afterburner loaded (phone or tablet: mobile defaults)" : "Afterburner loaded");
		JvmHints.log();
		if (OpalCompat.PRESENT) OpalCompat.log();
		if (Features.NET_METER.enabled()) CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> NetCommand.register(dispatcher));
		if (Features.SLOW_LINKS.enabled()) {
			CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> SlowCommand.register(dispatcher));
			ServerLifecycleEvents.SERVER_STARTED.register(SlowLinks::running);
			ServerLifecycleEvents.SERVER_STOPPED.register(server -> SlowLinks.running(null));
			ServerTickEvents.END_SERVER_TICK.register(server -> SlowLinks.tick());
		}
		if (Boolean.getBoolean("afterburner.checkHeightmaps") && Features.LINK_HEIGHTMAPS.enabled()) {
			ServerTickEvents.END_SERVER_TICK.register(com.afterburner.network.HeightmapCheck::tick);
		}
		if (Boolean.getBoolean("afterburner.mixinAudit")) {
			LOGGER.info("Mixin audit: applying every mixin");
			org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
			LOGGER.info("Mixin audit done");
		}
		if (Features.CHUNK_LINK.enabled()) com.afterburner.network.ChunkLink.registerPayloads();
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
