package com.afterburner.dev;

import com.afterburner.DevCounters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = "afterburner_dev", name = "Afterburner dev runs", version = "1", clientSideOnly = true)
public final class DevMod {
	private static final Logger LOGGER = LogManager.getLogger("AfterburnerDev");
	private static final String WORLD = System.getProperty("afterburner.dev.world");
	private static final long SEED = Long.getLong("afterburner.dev.seed", 1122L);
	private static final int TNT_ROUNDS = Integer.getInteger("afterburner.dev.tnt", 0);
	private static final boolean SHOTS = Boolean.getBoolean("afterburner.dev.shots");
	private static final int QUIT = Integer.getInteger("afterburner.dev.quit", 0);
	private static final boolean TRAVEL = Boolean.getBoolean("afterburner.dev.travel");
	private static final int PAUSE = Integer.getInteger("afterburner.dev.pause", 0);
	private static final boolean LAB = Boolean.getBoolean("afterburner.dev.lab");
	private final DevLab lab = new DevLab();

	private boolean launched;
	private long worldSince = -1;
	private int serverTicks;
	private int shotsTaken;
	private long nextShotAt = 15_000;
	private int roundsDone;
	private int travelled;
	private boolean paused;
	private int shotDimension;
	private long dimensionSince = -1;

	@Mod.EventHandler
	public void init(FMLInitializationEvent event) {
		if (WORLD != null) MinecraftForge.EVENT_BUS.register(this);
	}

	@SubscribeEvent
	public void clientTick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) return;
		Minecraft mc = Minecraft.getMinecraft();
		if (!launched && mc.currentScreen instanceof GuiMainMenu) {
			launched = true;
			LOGGER.info("Dev run: opening world {} (seed {})", WORLD, SEED);
			mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(SEED, GameType.CREATIVE, true, false, WorldType.DEFAULT));
			return;
		}
		if (mc.world == null || mc.player == null) return;
		long now = System.currentTimeMillis();
		if (worldSince < 0) {
			worldSince = now;
			LOGGER.info("Dev run: in the world");
		}
		long in = now - worldSince;
		if (PAUSE > 0 && !paused && in >= PAUSE * 1000L) {
			paused = true;
			LOGGER.info("Dev run: pause menu; heap {} MB used of {} MB held", used() >> 20, Runtime.getRuntime().totalMemory() >> 20);
			mc.displayInGameMenu();
		}
		if (QUIT > 0 && in >= QUIT * 1000L) {
			LOGGER.info("Dev run: quitting after {} s; heap {} MB used of {} MB held; {}; {}", QUIT, used() >> 20, Runtime.getRuntime().totalMemory() >> 20,
					DevCounters.summary(), com.afterburner.Checks.summary());
			if (com.afterburner.Checks.SECTION_KINDS.on) LOGGER.info("Dev run: block kind skips checked: {}", com.afterburner.world.SectionKinds.checkedSummary());
			mc.shutdown();
		}
	}

	@SubscribeEvent
	public void renderTick(TickEvent.RenderTickEvent event) {
		if (event.phase != TickEvent.Phase.END || !SHOTS || worldSince < 0) return;
		Minecraft mc = Minecraft.getMinecraft();
		if (mc.world == null || mc.player == null) return;
		long now = System.currentTimeMillis();
		if (mc.player.dimension != shotDimension && dimensionSince < 0) dimensionSince = now;
		if (dimensionSince >= 0 && now - dimensionSince >= 8_000) {
			shotDimension = mc.player.dimension;
			dimensionSince = -1;
			shoot(mc, "dim" + shotDimension);
			return;
		}
		if (now - worldSince < nextShotAt) return;
		shoot(mc, String.valueOf(++shotsTaken));
		nextShotAt = roundsDone < TNT_ROUNDS ? 20_000 + roundsDone * 10_000L + 3_000 : Long.MAX_VALUE;
	}

	private void shoot(Minecraft mc, String tag) {
		String name = "dev-" + tag + ".png";
		ScreenShotHelper.saveScreenshot(mc.gameDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
		LOGGER.info("Dev run: screenshot {} at {} s; {}", name, (System.currentTimeMillis() - worldSince) / 1000, DevCounters.summary());
	}

	private static long used() {
		Runtime r = Runtime.getRuntime();
		return r.totalMemory() - r.freeMemory();
	}

	@SubscribeEvent
	public void serverTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) return;
		MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
		if (server == null || server.getPlayerList().getPlayers().isEmpty()) return;
		serverTicks++;
		EntityPlayerMP traveller = server.getPlayerList().getPlayers().get(0);
		if (LAB && traveller.dimension == 0) lab.tick(server, server.getWorld(0), new BlockPos(traveller), serverTicks);
		int travelAt = 400 + TNT_ROUNDS * 200 + 300;
		if (TRAVEL && travelled < 2 && serverTicks >= travelAt + travelled * 300) {
			int to = travelled == 0 ? -1 : 1;
			travelled++;
			LOGGER.info("Dev run: off to dimension {}", to);
			traveller.capabilities.isFlying = true;
			traveller.sendPlayerAbilities();
			traveller.changeDimension(to, (world, entity, yaw) -> {
				double x = to == 1 ? 100.5D : entity.posX, z = to == 1 ? 0.5D : entity.posZ;
				entity.setLocationAndAngles(x, to == 1 ? 80.0D : 100.0D, z, 0.0F, 30.0F);
				entity.motionX = entity.motionY = entity.motionZ = 0.0D;
			});
			return;
		}
		if (TNT_ROUNDS <= 0 || roundsDone >= TNT_ROUNDS) return;
		WorldServer world = server.getWorld(0);
		if (world.playerEntities.isEmpty()) return;
		if (serverTicks < 400 + roundsDone * 200) return;
		EntityPlayerMP player = (EntityPlayerMP) world.playerEntities.get(0);
		if (roundsDone == 0) {
			player.connection.setPlayerLocation(player.posX, player.posY, player.posZ, 0.0F, 25.0F);
		}
		BlockPos center = world.getHeight(new BlockPos(player.posX, 0, player.posZ + 16));
		for (int i = 0; i < 24; i++) {
			double dx = (i % 6 - 2.5) * 1.5, dz = (i / 6 - 1.5) * 1.5;
			EntityTNTPrimed tnt = new EntityTNTPrimed(world, center.getX() + 0.5 + dx, center.getY() + 1.0, center.getZ() + 0.5 + dz, null);
			tnt.setFuse(40 + i);
			world.spawnEntity(tnt);
		}
		roundsDone++;
		LOGGER.info("Dev run: TNT round {} at {}", roundsDone, center);
	}
}
