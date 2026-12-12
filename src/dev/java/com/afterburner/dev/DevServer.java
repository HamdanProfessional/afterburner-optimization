package com.afterburner.dev;

import com.afterburner.Checks;
import com.afterburner.DevCounters;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = "afterburner_devserver", name = "Afterburner dev server", version = "1", serverSideOnly = true, acceptableRemoteVersions = "*")
public final class DevServer {
	private static final Logger LOGGER = LogManager.getLogger("AfterburnerDev");
	private static final int QUIT = Integer.getInteger("afterburner.dev.serverQuit", 0);
	private static final boolean LAB = Boolean.getBoolean("afterburner.dev.lab");
	private final DevLab lab = new DevLab();
	private int labTicks;
	private net.minecraft.util.math.BlockPos labAt;

	private int ticks;
	private long started;

	@Mod.EventHandler
	public void init(FMLInitializationEvent event) {
		if (QUIT > 0) MinecraftForge.EVENT_BUS.register(this);
	}

	@SubscribeEvent
	public void serverTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) return;
		MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
		if (ticks++ == 0) {
			started = System.currentTimeMillis();
			LOGGER.info("Dev server: ticking");
		}
		long in = System.currentTimeMillis() - started;
		if (LAB && server.getCurrentPlayerCount() > 0) {
			net.minecraft.world.WorldServer world = server.getWorld(0);
			if (labAt == null) labAt = world.getTopSolidOrLiquidBlock(world.getSpawnPoint());
			lab.tick(server, world, labAt, labTicks++);
		}
		if (ticks % 200 == 0) LOGGER.info("Dev server: {} s in, {} players", in / 1000, server.getCurrentPlayerCount());
		if (in >= QUIT * 1000L && !server.isServerStopped()) {
			LOGGER.info("Dev server: quitting after {} s; {}; {}", QUIT, DevCounters.summary(), Checks.summary());
			MinecraftForge.EVENT_BUS.unregister(this);
			server.initiateShutdown();
		}
	}
}
