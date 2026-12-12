package com.afterburner.bench.client;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.Platform;
import com.afterburner.bench.MemoryReport;
import com.afterburner.bench.Reports;
import com.afterburner.bench.Stats;
import com.afterburner.bench.TickCommand;
import com.afterburner.bench.TickRecorder;
import com.afterburner.client.gui.SettingsScreen;
import com.afterburner.client.render.AnimatedSprites;
import com.afterburner.client.render.BiomeMemo;
import com.afterburner.client.render.ChunkBatcher;
import com.afterburner.client.render.LeafCulling;
import com.afterburner.client.render.LightMemo;
import com.afterburner.client.render.OcclusionRays;
import com.afterburner.client.render.EntityCulling;
import com.afterburner.client.render.OcclusionCulling;
import com.afterburner.client.render.OffscreenBuilds;
import com.afterburner.client.render.SectionFaces;
import com.afterburner.client.render.TranslucentCulling;
import com.afterburner.tick.TickParking;
import com.mojang.blaze3d.platform.GlUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import org.jspecify.annotations.Nullable;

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
	private static final Path DIR = Platform.gameDir().resolve("afterburner");

	private static AutoBench instance;

	private final String label;
	private final int renderDistance;
	private final int seconds;
	private final boolean quit;
	private final int pauseSeconds;
	private final int altitude, pitch, offsetX, offsetZ;
	private final @Nullable String biome;
	private final double fly;
	private double flyX, flyY, flyZ;
	private final @Nullable String command;
	private final boolean f3;
	private boolean f3Saved;
	private final int shots;
	private int shotsTaken;
	private final boolean lidTest;
	private int lidStep;
	private final boolean still;

	private enum Phase { WAIT_WORLD, WARMUP, SETTLE, MEASURE, PAUSED, SCREENS, DONE }

	private Phase phase = Phase.WAIT_WORLD;
	private long joinedAt, spinOrigin, phaseStart, lastChange, lastLog;
	private int lastChunks = -1;
	private boolean wasBusy;
	private long readyAt;
	private long busySince;
	private int circles, throttledFrames;
	private static final int STILLS = Integer.getInteger("afterburner.benchStills", 0);
	private int stills;
	private static final boolean SCREENS = Boolean.getBoolean("afterburner.benchScreens");
	private int screensShown;
	private FrameRecorder.Run measured;
	private TickRecorder.Session serverTicks;
	private long[] serverTickTimes;
	private double serverTps;

	private AutoBench(Properties p) {
		label = p.getProperty("label", "run");
		renderDistance = Integer.parseInt(p.getProperty("renderDistance", "16"));
		seconds = Integer.parseInt(p.getProperty("seconds", "20"));
		quit = !"false".equals(p.getProperty("quit"));
		pauseSeconds = Integer.parseInt(p.getProperty("pauseSeconds", "0"));
		altitude = Integer.parseInt(p.getProperty("altitude", "40"));
		pitch = Integer.parseInt(p.getProperty("pitch", "15"));
		offsetX = Integer.parseInt(p.getProperty("offsetX", "0"));
		offsetZ = Integer.parseInt(p.getProperty("offsetZ", "0"));
		biome = p.getProperty("biome");
		fly = Double.parseDouble(p.getProperty("fly", "0"));
		command = p.getProperty("command");
		shots = Integer.parseInt(p.getProperty("shots", "0"));
		still = "true".equals(p.getProperty("still"));
		lidTest = "true".equals(p.getProperty("lidTest"));
		f3 = "true".equals(p.getProperty("f3"));
	}

	private static final long STALE_MILLIS = 15 * 60 * 1000;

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
		Afterburner.LOGGER.info("Auto benchmark armed: {} (optimizations on: {}, shaders {}, far terrain {})", p, java.util.Arrays.stream(com.afterburner.Features.values()).filter(com.afterburner.Features::enabled).count(), com.afterburner.labs.LabsFeatures.SHADERS, com.afterburner.labs.LabsFeatures.FAR_TERRAIN);
	}

	public static boolean active() {
		return instance != null;
	}

	private static int ignoredInput;

	public static boolean ignoresInput(boolean count) {
		if (instance == null) return false;
		if (count) ignoredInput++;
		return true;
	}

	public static boolean busy() {
		return instance != null && instance.phase != Phase.PAUSED && instance.phase != Phase.DONE;
	}

	public static void onFrame(Minecraft mc) {
		if (instance != null) instance.frame(mc, System.nanoTime());
	}

	private static int compileQueue(Minecraft mc) {
		try {
			return mc.levelRenderer.getSectionRenderDispatcher().getToBatchCount();
		} catch (RuntimeException e) {
			return -1;
		}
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
				if (now - lastLog > 5_000_000_000L) {
					lastLog = now;
					Afterburner.LOGGER.info("Auto benchmark warmup: {} FPS, {} chunks, {} sections waiting to build", mc.getFps(),
							mc.level.getChunkSource().getLoadedChunksCount(), compileQueue(mc));
				}
				int chunks = mc.level.getChunkSource().getLoadedChunksCount();
				boolean busy = !mc.levelRenderer.hasRenderedAllSections();
				if (BuildLog.ENABLED) BuildLog.frame(now - joinedAt, chunks, busy, compileQueue(mc));
				if (!busy) busySince = 0;
				else if (busySince == 0) busySince = now;
				boolean building = busySince != 0 && now - busySince > 50_000_000L;
				if (chunks != lastChunks || building) {
					lastChunks = chunks;
					lastChange = now;
					if (building) wasBusy = true;
				}
				long circle = seconds * 1_000_000_000L;
				boolean settled = now - lastChange > circle && wasBusy;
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
				if (stills < STILLS && now - phaseStart > 500_000_000L) {
					Screenshot.grab(mc.gameDirectory, "autobench-" + label + "-still" + stills + ".png", mc.getMainRenderTarget(), m -> {
					});
					stills++;
				}
				if (now - phaseStart > 1_000_000_000L && stills >= STILLS) {
					Screenshot.grab(mc.gameDirectory, "autobench-" + label + ".png", mc.getMainRenderTarget(), m -> {
					});
					phase = Phase.MEASURE;
					spinOrigin = now;
					flyX = mc.player.getX();
					flyY = mc.player.getY();
					flyZ = mc.player.getZ();
					SectionFaces.drawnQuads = SectionFaces.totalQuads = 0;
					TranslucentCulling.drawnQuads = TranslucentCulling.totalQuads = 0;
					ChunkBatcher.drawCalls = ChunkBatcher.sectionDraws = 0;
					AnimatedSprites.updates = AnimatedSprites.redrawn = AnimatedSprites.skipped = 0;
					BiomeMemo.reset();
					BuildTimes.reset();
					LightMemo.reset();
					OcclusionRays.reset();
					LeafCulling.reset();
					VisibilityTimes.reset();
					GpuTimers.reset();
					GpuTimers.measuring = true;
					FrameWaits.reset();
					FrameWaits.measuring = true;
					FrameSections.reset();
					FrameSections.measuring = true;
					OcclusionProbe.reset();
					OcclusionCulling.resetStats();
					EntityCulling.resetStats();
					OcclusionCulling.measuring = true;
					OcclusionProbe.measuring = true;
					BenchProfile.start();
					TickParking.reset();
					serverTicks = mc.getSingleplayerServer() != null ? TickRecorder.start() : null;
					if (command != null) runCommands(mc, command.split("[|]"));
					Afterburner.LOGGER.info("Auto benchmark: window active {}, GLFW focused {}", mc.isWindowActive(),
							GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED) != 0);
					if (f3) debugScreen(mc, true);
					marker("measure");
					FrameRecorder.start(seconds, run -> {
						GpuTimers.measuring = false;
						FrameWaits.measuring = false;
						FrameSections.measuring = false;
						OcclusionProbe.measuring = false;
						OcclusionCulling.measuring = false;
						BenchProfile.stop();
						if (serverTicks != null) {
							serverTickTimes = serverTicks.stop();
							serverTps = serverTicks.tps();
						}
						if (pauseSeconds <= 0 || run == null) {
							finish(mc, run);
							return;
						}
						measured = run;
						phase = Phase.PAUSED;
						phaseStart = System.nanoTime();
						mc.pauseGame(false);
						marker("paused");
					});
				}
			}
			case MEASURE -> {
				if (lidTest) lidTest(mc, now);
				else if (still) look(mc, 0.0f);
				else if (fly > 0) fly(mc, now);
				else spin(mc, now);
				if (shotsTaken < shots && now - spinOrigin > (shotsTaken + 1) * (seconds * 1_000_000_000L) / (shots + 1)) {
					shotsTaken++;
					Screenshot.grab(mc.gameDirectory, "autobench-" + label + "-shot" + shotsTaken + ".png", mc.getMainRenderTarget(), m -> {
					});
				}
				if (f3 && !f3Saved && now - spinOrigin > seconds * 500_000_000L) {
					Screenshot.grab(mc.gameDirectory, "autobench-" + label + "-f3.png", mc.getMainRenderTarget(), m -> {
					});
					f3Saved = true;
				}
				if (BuildLog.ENABLED) BuildLog.frame(now - joinedAt, mc.level.getChunkSource().getLoadedChunksCount(), !mc.levelRenderer.hasRenderedAllSections(), compileQueue(mc));
				if (GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_ICONIFIED) != 0) throttledFrames++;
			}
			case PAUSED -> {
				if (now - phaseStart > pauseSeconds * 1_000_000_000L) finish(mc, measured);
			}
			case SCREENS -> {
				if (now - phaseStart < 2_000_000_000L) return;
				String[] steps = {"video", "GENERAL", "RENDER", "MEMORY", "WORLD", "NETWORK", "OTHER", "search"};
				String name = screensShown < steps.length ? steps[screensShown].toLowerCase(java.util.Locale.ROOT) : "end";
				Screenshot.grab(mc.gameDirectory, "autobench-" + label + "-" + name + ".png", mc.getMainRenderTarget(), m -> {
				});
				Afterburner.LOGGER.info("Auto benchmark: saved the {} screen ({})", name, mc.screen == null ? "none" : mc.screen.getClass().getName());
				phaseStart = now;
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

	private void setUp(Minecraft mc, MinecraftServer server) {
		mc.options.renderDistance().set(renderDistance);
		mc.options.simulationDistance().set(Math.min(8, renderDistance));
		mc.options.enableVsync().set(false);
		mc.options.framerateLimit().set(260);
		debugScreen(mc, false);
		server.execute(() -> {
			var commands = server.getCommands();
			var source = server.createCommandSourceStack().withSuppressedOutput();
			for (String c : List.of("gamemode creative @a", "time set noon", "weather clear 1000000", "gamerule advance_time false",
					"gamerule advance_weather false", "gamerule spawn_mobs false")) {
				commands.performPrefixedCommand(source, c);
			}
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				BlockPos at = server.overworld().getSharedSpawnPos().offset(offsetX, 0, offsetZ);
				if (biome != null) at = inBiome((ServerLevel) p.level(), at, biome);
				p.level().getChunk(at.getX() >> 4, at.getZ() >> 4);
				int ground = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
				p.teleportTo(at.getX() + 0.5, ground + altitude, at.getZ() + 0.5);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
			}
		});
	}

	private static void runCommands(Minecraft mc, String[] commands) {
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null) {
			if (mc.getConnection() != null) for (String c : commands) mc.getConnection().sendCommand(c.trim());
			return;
		}
		runCommands(server, commands, 0);
	}

	private static void runCommands(MinecraftServer server, String[] commands, int from) {
		server.execute(() -> {
			for (int i = from; i < commands.length; i++) {
				String c = commands[i].trim();
				if (c.startsWith("wait ")) {
					int next = i + 1;
					long ms = Long.parseLong(c.substring(5).trim()) * 50;
					Thread t = new Thread(() -> {
						try {
							Thread.sleep(ms);
						} catch (InterruptedException e) {
							return;
						}
						runCommands(server, commands, next);
					}, "AutoBench wait");
					t.setDaemon(true);
					t.start();
					return;
				}
				for (ServerPlayer p : server.getPlayerList().getPlayers()) {
					if (c.startsWith("useall ")) {
						String id = c.substring(7).trim();
						try {
							java.lang.reflect.Field f = net.minecraft.world.level.Level.class.getDeclaredField("blockEntityTickers");
							f.setAccessible(true);
							for (Object o : new java.util.ArrayList<>((java.util.List<?>) f.get(p.serverLevel()))) {
								BlockPos pos = ((net.minecraft.world.level.block.entity.TickingBlockEntity) o).getPos();
								net.minecraft.world.level.block.state.BlockState state = p.serverLevel().getBlockState(pos);
								if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(id)) continue;
								if (pos.distSqr(p.blockPosition()) < 512 * 512) continue;
								var result = state.useWithoutItem(p.serverLevel(), p, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos),
										net.minecraft.core.Direction.UP, pos, false));
								Afterburner.LOGGER.info("Auto benchmark: used {} at {}: {}", state, pos, result);
							}
						} catch (ReflectiveOperationException e) {
							Afterburner.LOGGER.warn("Auto benchmark: useall failed", e);
						}
					} else if (c.startsWith("use ")) {
						String[] a = c.substring(4).trim().split(" +");
						BlockPos pos = p.blockPosition().offset(Integer.parseInt(a[0].replace("~", "0").replace("0-", "-")),
								Integer.parseInt(a[1].replace("~", "0").replace("0-", "-")), Integer.parseInt(a[2].replace("~", "0").replace("0-", "-")));
						net.minecraft.world.level.block.state.BlockState state = p.serverLevel().getBlockState(pos);
						var result = state.useWithoutItem(p.serverLevel(), p, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos),
								net.minecraft.core.Direction.UP, pos, false));
						Afterburner.LOGGER.info("Auto benchmark: used {} at {}: {}", state, pos, result);
					} else {
						server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), c);
					}
				}
			}
		});
	}

	private static void debugScreen(Minecraft mc, boolean visible) {
		if (mc.getDebugOverlay().showDebugScreen() != visible) mc.getDebugOverlay().toggleOverlay();
	}

	private static BlockPos inBiome(ServerLevel level, BlockPos from, String name) {
		ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, ResourceLocation.parse(name));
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

	private void spin(Minecraft mc, long now) {
		double turns = (now - spinOrigin) / (seconds * 1e9);
		if (phase == Phase.WARMUP) circles = (int) turns;
		look(mc, (float) (turns % 1.0 * 360.0));
	}

	private void fly(Minecraft mc, long now) {
		if (mc.player == null) return;
		mc.player.setDeltaMovement(Vec3.ZERO);
		mc.player.moveTo(flyX, flyY, flyZ + (now - spinOrigin) / 1e9 * fly, 0, pitch);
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
		GpuTimers.measuring = false;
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
		if (Features.PARKED_TICKS.enabled()) lines.add(TickParking.summary());
		boolean mdi = false;
		double skipped = SectionFaces.totalQuads == 0 ? 0 : 100.0 * (1 - (double) SectionFaces.drawnQuads / SectionFaces.totalQuads);
		lines.add("GPU: " + GlUtil.getRenderer() + " (OpenGL " + GlUtil.getOpenGLVersion() + (ChunkBatcher.ENABLED ? ", batched draws" : ", separate draws") + "), "
				+ Reports.modsLine());
		if (ignoredInput > 0) lines.add("Ignored " + ignoredInput + " key presses and clicks during the run (the window had focus)");
		if (throttledFrames > 0) lines.add("WARNING: " + throttledFrames + " frames were slowed down by the game (window minimized?), the result is not valid");
		if (SectionFaces.totalQuads > 0) lines.add("Face culling left out " + Reports.f1(skipped) + "% of opaque quads");
		if (TranslucentCulling.totalQuads > 0) lines.add("Translucent face culling left out "
				+ Reports.f1(100.0 * (1 - (double) TranslucentCulling.drawnQuads / TranslucentCulling.totalQuads)) + "% of water, glass and ice quads");
		if (OcclusionCulling.testedSections > 0) lines.add("Occlusion culling: " + Reports.f1(100.0 * OcclusionCulling.hiddenSections / OcclusionCulling.testedSections)
				+ "% of sections hidden behind nearer terrain (" + OcclusionCulling.testedFrames + " frames tested), " + Reports.f0((double) OcclusionCulling.leftOutSections / f.count())
				+ " sections left out per frame");
		if (OcclusionCulling.testedObjects > 0) lines.add("Entity culling: " + Reports.f1(100.0 * OcclusionCulling.hiddenObjects / OcclusionCulling.testedObjects)
				+ "% of entity and block entity tests hidden, left out per frame: " + Reports.f1((double) EntityCulling.culledEntities / f.count())
				+ " entities, " + Reports.f1((double) EntityCulling.culledBlockEntities / f.count()) + " block entities");
		if (OffscreenBuilds.built > 0) lines.add("Off-screen chunk building: " + OffscreenBuilds.built + " sections built before they were on screen");
		if (ChunkBatcher.drawCalls > 0) lines.add("Chunk batching: " + Reports.f0((double) ChunkBatcher.drawCalls / f.count()) + " draw calls per frame for "
				+ Reports.f0((double) ChunkBatcher.sectionDraws / f.count()) + " section draws");
		if (AnimatedSprites.updates > 0) lines.add("Visible-only animations: per update " + Reports.f1((double) AnimatedSprites.redrawn / AnimatedSprites.updates)
				+ " block textures redrawn, " + Reports.f1((double) AnimatedSprites.skipped / AnimatedSprites.updates) + " left out (" + AnimatedSprites.updates + " updates)");
		lines.add(BuildTimes.line());
		lines.add(VisibilityTimes.line());
		if (Features.FAST_BIOME_BLEND.enabled()) lines.add(BiomeMemo.summary());
		if (Features.SMOOTH_LIGHT_CACHE.enabled()) lines.add(LightMemo.summary());
		if (Features.FAST_VISIBILITY.enabled()) lines.add(OcclusionRays.summary());
		if (Features.LEAF_CULLING.enabled()) lines.add(LeafCulling.summary());
		lines.addAll(GpuTimers.lines());
		lines.addAll(FrameWaits.lines());
		lines.addAll(FrameSections.lines());
		lines.addAll(OcclusionProbe.lines());
		String memory = MemoryReport.write("autobench-" + label) + " | " + ChunkBufferStats.line(mc);
		lines.add(memory);
		Reports.write("autobench-" + label, lines);
		double[] cpu = FrameSections.fps();
		String json = String.format(Locale.ROOT,
				"{\"label\":\"%s\",\"rd\":%d,\"fps\":%.1f,\"low1\":%.1f,\"low01\":%.1f,\"avgMs\":%.3f,\"p99Ms\":%.3f,\"maxMs\":%.2f,"
						+ "\"stutters\":%d,\"frames\":%d,\"readyS\":%.1f,\"mdi\":%b,\"culledPct\":%.1f,\"throttled\":%d,\"features\":\"%s\",\"memory\":\"%s\","
						+ "\"cpuFps\":%.1f,\"cpuLow1\":%.1f,\"cpuLow01\":%.1f}",
				label, renderDistance, fps, Stats.fps(f.p99Ms()), Stats.fps(f.p999Ms()), f.avgMs(), f.p99Ms(), f.maxMs(),
				f.over50Ms(), f.count(), ready, mdi, skipped, throttledFrames, Features.summary(), memory, cpu[0], cpu[1], cpu[2]);
		try {
			Files.writeString(DIR.resolve("autobench-results.jsonl"), json + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			Afterburner.LOGGER.warn("Couldn't save auto benchmark results", e);
		}
		Afterburner.LOGGER.info("Auto benchmark: {}", String.join(" | ", lines));
		if (SCREENS && quit) {
			phase = Phase.SCREENS;
			phaseStart = System.nanoTime();
			mc.setScreen(videoSettings(mc));
			return;
		}
		if (quit) mc.stop();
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

	private void lidTest(Minecraft mc, long now) {
		look(mc, 0.0f);
		double at = (now - spinOrigin) / (seconds * 1e9);
		double[] when = {0.25, 0.35, 0.42, 0.6, 0.63, 0.73, 0.78, 0.97};
		if (lidStep >= when.length || at < when[lidStep]) return;
		int step = lidStep++;
		if (step % 2 == 1) {
			String name = step == 1 ? "-open.png" : step == 3 ? "-shut.png" : step == 5 ? "-crack.png" : "-end.png";
			Screenshot.grab(mc.gameDirectory, "autobench-" + label + name, mc.getMainRenderTarget(),  m -> {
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
}
