package com.afterburner;

import com.afterburner.client.ClientSetup;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = Afterburner.MOD_ID, name = "Afterburner", version = Tags.VERSION, acceptedMinecraftVersions = "[1.12.2]",
		dependencies = "required-after:mixinbooter", acceptableRemoteVersions = "*")
public final class Afterburner {
	public static final String MOD_ID = "afterburner";
	public static final Logger LOGGER = LogManager.getLogger("Afterburner");

	@Mod.EventHandler
	public void preInit(FMLPreInitializationEvent event) {
		if (event.getSide().isClient()) ClientSetup.preInit();
	}

	@Mod.EventHandler
	public void init(net.minecraftforge.fml.common.event.FMLInitializationEvent event) {
		if (Features.SHARED_CHUNK_PACKETS.enabled()) net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.afterburner.network.ChunkPackets());
	}

	@Mod.EventHandler
	public void postInit(FMLPostInitializationEvent event) {
		List<String> on = new ArrayList<>(), off = new ArrayList<>();
		for (Features f : Features.values()) (f.enabled() ? on : off).add(f.key);
		LOGGER.info("Afterburner {}: {} optimizations on {}, off {}", Tags.VERSION, on.size(), on, off);
	}
}
