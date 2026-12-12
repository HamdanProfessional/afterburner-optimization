package com.afterburner.bench.client;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.bench.MemoryReport;
import com.afterburner.bench.Reports;
import com.afterburner.bench.Stats;
import com.afterburner.bench.TickCommand;
import com.afterburner.bench.TickRecorder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.Screen;
import com.afterburner.client.gui.SettingsScreen;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class AutoBench {
	private static final Path DIR = FabricLoader.getInstance().getGameDir().resolve("afterburner");
	private static final long STALE_MILLIS = 15 * 60 * 1000;

	private static AutoBench instance;
	private static int ignoredInput;

	private final String label;
	private final int renderDistance;
	private final int seconds;
	private final boolean quit;
	private final int altitude, pitch, offsetX, offsetZ;
	private final @Nullable String biome;
	private final double fly;
	private double flyX, flyY, flyZ;
	private final @Nullable String command;
	private final boolean midShot;
	private boolean midSaved;
	private final boolean lidTest;
	private int lidStep;

	private enum Phase { WAIT_WORLD, WARMUP, SETTLE, MEASURE, SCREENS, DONE }

	private Phase phase = Phase.WAIT_WORLD;
	private static final boolean SCREENS = Boolean.getBoolean("afterburner.benchScreens");
	private int screensShown;
	private long screensAt;
	private long joinedAt, spinOrigin, phaseStart, lastChange, lastLog, readyAt;
	private int lastChunks = -1;
	private boolean wasBusy;
	private long busySince;
	private int circles, throttledFrames;
	private TickRecorder.Session serverTicks;
	private long[] serverTickTimes;
	private double serverTps;

	private AutoBench(Properties p) {
		label = p.getProperty("label", "run");
		renderDistance = Integer.parseInt(p.getProperty("renderDistance", "16"));
		seconds = Integer.parseInt(p.getProperty("seconds", "20"));
		quit = !"false".equals(p.getProperty("quit"));
		altitude = Integer.parseInt(p.getProperty("altitude", "40"));
		pitch = Integer.parseInt(p.getProperty("pitch", "15"));
		offsetX = Integer.parseInt(p.getProperty("offsetX", "0"));
		offsetZ = Integer.parseInt(p.getProperty("offsetZ", "0"));
		biome = p.getProperty("biome");
		fly = Double.parseDouble(p.getProperty("fly", "0"));
		command = p.getProperty("command");
		midShot = "true".equals(p.getProperty("midShot"));
		lidTest = "true".equals(p.getProperty("lidTest"));
	}

	public static void init() {
		Path file = DIR.resolve("autobench.properties");
		if (!Files.exists(file)) return;
		Properties p = new Properties();
		boolean stale;
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			p.load(r);
			stale = Files.getLastModifiedTime(file).toMillis() < System.currentTimeMillis() - STALE_MILLIS;
			Files.delete(file);
		} catch (IOException e) {
			Afterburner.LOGGER.warn("Couldn't read {}", file, e);
			return;
		}
		if (stale) {
			Afterburner.LOGGER.warn("Ignored an old benchmark request ({}): {}", file, p);
			return;
		}
		instance = new AutoBench(p);
		Afterburner.LOGGER.info("Auto benchmark armed: {}", p);
	}

	public static boolean active() {
		return instance != null;
	}

	public static boolean ignoresInput(boolean count) {
		if (instance == null) return false;
		if (count) ignoredInput++;
		return true;
	}

	public static boolean busy() {
		return instance != null && instance.phase != Phase.DONE;
	}

	public static void onFrame(Minecraft mc) {
		if (instance != null) instance.frame(mc, System.nanoTime());
	}

	private void frame(Minecraft mc, long now) {
		switch (phase) {
			case WAIT_WORLD -> {
				MinecraftServer server = mc.getSingleplayerServer();
				if (mc.level == null || mc.player == null || server == null || mc.screen != null) return;
				setUp(mc, server);
				joinedAt = spinOrigin = phaseStart = lastChange = now;
				phase = Phase.WARMUP;
				marker("warmup");
			}
			case WARMUP -> {
				spin(mc, now);
				int chunks = mc.level.getChunkSource().getLoadedChunksCount();
				if (now - lastLog > 5_000_000_000L) {
					lastLog = now;
					Afterburner.LOGGER.info("Auto benchmark warmup: {} FPS, {} chunks, {} sections waiting to build", mc.getFps(), chunks,
							mc.levelRenderer.getSectionRenderDispatcher().getCompileQueueSize());
				}
				boolean busy = !mc.levelRenderer.hasRenderedAllSections();
				if (!busy) busySince = 0;
				else if (busySince == 0) busySince = now;
				boolean building = busySince != 0 && now - busySince > 50_000_000L;
				if (chunks != lastChunks || building) {
					lastChunks = chunks;
					lastChange = now;
					if (building) wasBusy = true;
				}
				boolean settled = now - lastChange > seconds * 1_000_000_000L && wasBusy;
				boolean timeout = now - joinedAt > 240_000_000_000L;
				if (settled || timeout) {
					readyAt = lastChange;
					if (timeout) Afterburner.LOGGER.warn("Auto benchmark: chunks never settled, measuring anyway");
					phase = Phase.SETTLE;
					phaseStart = now;
				}
			}
			case SETTLE -> {
				look(mc, 0);
				if (now - phaseStart > 1_000_000_000L) {
					Screenshot.grab(mc.gameDirectory, "autobench-" + label + ".png", mc.getMainRenderTarget(), 1, m -> {
					});
					phase = Phase.MEASURE;
					spinOrigin = now;
					flyX = mc.player.getX();
					flyY = mc.player.getY();
					flyZ = mc.player.getZ();
					serverTicks = mc.getSingleplayerServer() != null ? TickRecorder.start() : null;
					if (command != null && mc.getConnection() != null) for (String c : command.split("[|]")) mc.getConnection().sendCommand(c.trim());
					marker("measure");
					FrameRecorder.start(seconds, run -> {
						if (serverTicks != null) {
							serverTickTimes = serverTicks.stop();
							serverTps = serverTicks.tps();
						}
						finish(mc, run);
					});
				}
			}
			case MEASURE -> {
				if (midShot && !midSaved && now - spinOrigin > seconds * 500_000_000L) {
					Screenshot.grab(mc.gameDirectory, "autobench-" + label + "-mid.png", mc.getMainRenderTarget(), 1, m -> {
					});
					midSaved = true;
				}
				if (lidTest) lidTest(mc, now);
				else if (fly > 0) fly(mc, now);
				else spin(mc, now);
				if (GLFW.glfwGetWindowAttrib(mc.getWindow().handle(), GLFW.GLFW_ICONIFIED) != 0) throttledFrames++;
			}
			case SCREENS -> {
				if (now - screensAt < 2_000_000_000L) return;
				String[] steps = {"video", "GENERAL", "RENDER", "MEMORY", "WORLD", "NETWORK", "OTHER", "search"};
				String name = screensShown < steps.length ? steps[screensShown].toLowerCase(Locale.ROOT) : "end";
				Screenshot.grab(mc.gameDirectory, "autobench-" + label + "-" + name + ".png", mc.getMainRenderTarget(), 1, m -> {
				});
				Afterburner.LOGGER.info("Auto benchmark: saved the {} screen ({})", name, mc.screen == null ? "none" : mc.screen.getClass().getName());
				screensAt = now;
				int next = ++screensShown;
				if (next == 1) {
					mc.setScreen(new SettingsScreen(mc.screen, mc.options));
				} else if (next < steps.length && mc.screen instanceof SettingsScreen page) {
					showOnPage(page, steps[next]);
				} else {
					phase = Phase.DONE;
					mc.stop();
				}
			}
			case DONE -> {
			}
		}
	}

	private static Screen videoSettings(Minecraft mc) {
		try {
			return (Screen) Class.forName("net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen").getMethod("createScreen", Screen.class).invoke(null, (Object) null);
		} catch (ReflectiveOperationException e) {
			return new VideoSettingsScreen(null, mc, mc.options);
		}
	}

	private static void showOnPage(SettingsScreen page, String step) {
		try {
			if (step.equals("search")) {
				java.lang.reflect.Field f = SettingsScreen.class.getDeclaredField("search");
				f.setAccessible(true);
				((net.minecraft.client.gui.components.EditBox) f.get(page)).setValue("chunk");
				return;
			}
			Class<?> tabs = Class.forName(SettingsScreen.class.getName() + "$Tab");
			java.lang.reflect.Method open = SettingsScreen.class.getDeclaredMethod("openTab", tabs);
			open.setAccessible(true);
			for (Object t : tabs.getEnumConstants()) if (((Enum<?>) t).name().equals(step)) open.invoke(page, t);
		} catch (ReflectiveOperationException e) {
			Afterburner.LOGGER.warn("Auto benchmark: couldn't show {} on the settings page", step, e);
		}
	}

	private void setUp(Minecraft mc, MinecraftServer server) {
		mc.options.renderDistance().set(renderDistance);
		mc.options.simulationDistance().set(Math.min(8, renderDistance));
		mc.options.enableVsync().set(false);
		mc.options.framerateLimit().set(260);
		server.execute(() -> {
			var commands = server.getCommands();
			var source = server.createCommandSourceStack().withSuppressedOutput();
			for (String c : List.of("gamemode creative @a", "time set noon", "weather clear 1000000", "gamerule advance_time false",
					"gamerule advance_weather false", "gamerule spawn_mobs false")) {
				commands.performPrefixedCommand(source, c);
			}
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				BlockPos at = server.overworld().getRespawnData().pos().offset(offsetX, 0, offsetZ);
				if (biome != null) at = inBiome((ServerLevel) p.level(), at, biome);
				p.level().getChunk(at.getX() >> 4, at.getZ() >> 4);
				int ground = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
				p.teleportTo(at.getX() + 0.5, ground + altitude, at.getZ() + 0.5);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
			}
		});
	}

	private static BlockPos inBiome(ServerLevel level, BlockPos from, String name) {
		ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, Identifier.parse(name));
		int y = level.getSeaLevel();
		BlockPos best = null;
		int bestScore = 0;
		long bestDistance = Long.MAX_VALUE;
		for (int cx = -24; cx <= 24; cx++) {
			for (int cz = -24; cz <= 24; cz++) {
				int x = from.getX() + cx * 128, z = from.getZ() + cz * 128, score = 0;
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						if (level.getBiome(new BlockPos(x + dx * 64, y, z + dz * 64)).is(key)) score++;
					}
				}
				long distance = (long) cx * cx + (long) cz * cz;
				if (score > bestScore || score == bestScore && score > 0 && distance < bestDistance) {
					bestScore = score;
					bestDistance = distance;
					best = new BlockPos(x, y, z);
				}
			}
		}
		if (best == null) {
			Afterburner.LOGGER.warn("Benchmark: no {} biome near spawn, standing at spawn", name);
			return from;
		}
		Afterburner.LOGGER.info("Benchmark: standing in {} at {} {} ({}/25 of the area around)", name, best.getX(), best.getZ(), bestScore);
		return best;
	}

	private void lidTest(Minecraft mc, long now) {
		look(mc, 0.0f);
		double at = (now - spinOrigin) / (seconds * 1e9);
		double[] when = {0.25, 0.35, 0.42, 0.6, 0.63, 0.73, 0.78, 0.97};
		if (lidStep >= when.length || at < when[lidStep]) return;
		int step = lidStep++;
		if (step % 2 == 1) {
			String name = step == 1 ? "-open.png" : step == 3 ? "-shut.png" : step == 5 ? "-crack.png" : "-end.png";
			Screenshot.grab(mc.gameDirectory, "autobench-" + label + name, mc.getMainRenderTarget(), 1, m -> {
			});
			return;
		}
		MinecraftServer server = mc.getSingleplayerServer();
		BlockPos centre = mc.player.blockPosition();
		if (server != null) server.execute(() -> {
			ServerLevel level = server.getLevel(mc.player.level().dimension());
			if (level == null) return;
			int breaker = -1000;
			for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-8, -8, -8), centre.offset(8, 8, 8))) {
				var be = level.getBlockEntity(pos);
				if (be instanceof net.minecraft.world.level.block.entity.DecoratedPotBlockEntity) {
					if (step == 0) level.blockEvent(pos.immutable(), be.getBlockState().getBlock(), net.minecraft.world.level.block.entity.DecoratedPotBlockEntity.EVENT_POT_WOBBLES, 0);
					else if (step > 2) level.destroyBlockProgress(breaker--, pos.immutable(), step == 4 ? 7 : -1);
					continue;
				}
				boolean bell = be instanceof net.minecraft.world.level.block.entity.BellBlockEntity;
				if (!(bell || be instanceof net.minecraft.world.level.block.entity.LidBlockEntity || be instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity)) continue;
				if (bell && step == 0) level.blockEvent(pos.immutable(), be.getBlockState().getBlock(), 1, net.minecraft.core.Direction.NORTH.get3DDataValue());
				else if (bell && step == 2) continue;
				else if (step <= 2) level.blockEvent(pos.immutable(), be.getBlockState().getBlock(), 1, step == 0 ? 1 : 0);
				else level.destroyBlockProgress(breaker--, pos.immutable(), step == 4 ? 7 : -1);
			}
		});
	}

	private void spin(Minecraft mc, long now) {
		double turns = (now - spinOrigin) / (seconds * 1e9);
		if (phase == Phase.WARMUP) circles = (int) turns;
		look(mc, (float) (turns % 1.0 * 360.0));
	}

	private void fly(Minecraft mc, long now) {
		if (mc.player == null) return;
		mc.player.setDeltaMovement(Vec3.ZERO);
		mc.player.snapTo(flyX, flyY, flyZ + (now - spinOrigin) / 1e9 * fly, 0, pitch);
	}

	private void look(Minecraft mc, float yaw) {
		if (mc.player == null) return;
		mc.player.setYRot(yaw);
		mc.player.yRotO = yaw;
		mc.player.setXRot(pitch);
		mc.player.xRotO = pitch;
	}

	private static void marker(String name) {
		try {
			Files.writeString(DIR.resolve("autobench-phase.txt"), name);
		} catch (IOException ignored) {
		}
	}

	private void finish(Minecraft mc, FrameRecorder.Run run) {
		phase = Phase.DONE;
		marker("done");
		if (run == null) {
			Afterburner.LOGGER.warn("Auto benchmark: left the world before it finished");
			return;
		}
		Stats f = Stats.of(run.frames());
		double fps = f.count() / (f.totalMs() / 1000);
		double ready = (readyAt - joinedAt) / 1e9;
		List<String> lines = new ArrayList<>();
		lines.add("Auto benchmark \"" + label + "\": render distance " + renderDistance + ", " + mc.getWindow().getWidth() + "x"
				+ mc.getWindow().getHeight());
		lines.add("FPS avg " + Reports.f0(fps) + " | 1% low " + Reports.f0(Stats.fps(f.p99Ms())) + " | 0.1% low "
				+ Reports.f0(Stats.fps(f.p999Ms())) + " (" + Reports.f0(f.count()) + " frames)");
		lines.add("Frame time avg " + Reports.f2(f.avgMs()) + " ms | 99% " + Reports.f2(f.p99Ms()) + " | max " + Reports.f2(f.maxMs())
				+ " | stutters over 50 ms: " + f.over50Ms());
		lines.add("All chunks loaded and built " + Reports.f1(ready) + " s after joining (" + circles + " circles of warmup), "
				+ mc.level.getChunkSource().getLoadedChunksCount() + " chunks, " + mc.levelRenderer.countRenderedSections()
				+ " sections drawn at the end");
		if (serverTickTimes != null && serverTickTimes.length > 0) {
			for (String line : TickCommand.tickLines(Stats.of(serverTickTimes), serverTps)) lines.add("Server " + line);
		}
		if (ignoredInput > 0) lines.add("Ignored " + ignoredInput + " key presses and clicks during the run (the window had focus)");
		if (throttledFrames > 0) lines.add("WARNING: " + throttledFrames + " frames were slowed down by the game (window minimized?), the result is not valid");
		lines.add(Reports.modsLine());
		String memory = MemoryReport.write("autobench-" + label);
		lines.add(memory);
		Reports.write("autobench-" + label, lines);
		String json = String.format(Locale.ROOT,
				"{\"label\":\"%s\",\"rd\":%d,\"fps\":%.1f,\"low1\":%.1f,\"low01\":%.1f,\"avgMs\":%.3f,\"p99Ms\":%.3f,\"maxMs\":%.2f,"
						+ "\"stutters\":%d,\"frames\":%d,\"readyS\":%.1f,\"throttled\":%d,\"features\":\"%s\",\"memory\":\"%s\"}",
				label, renderDistance, fps, Stats.fps(f.p99Ms()), Stats.fps(f.p999Ms()), f.avgMs(), f.p99Ms(), f.maxMs(),
				f.over50Ms(), f.count(), ready, throttledFrames, Features.summary(), memory);
		try {
			Files.writeString(DIR.resolve("autobench-results.jsonl"), json + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			Afterburner.LOGGER.warn("Couldn't save auto benchmark results", e);
		}
		Afterburner.LOGGER.info("Auto benchmark: {}", String.join(" | ", lines));
		if (SCREENS && quit) {
			phase = Phase.SCREENS;
			screensAt = System.nanoTime();
			mc.setScreen(videoSettings(mc));
			return;
		}
		if (quit) mc.stop();
	}
}
