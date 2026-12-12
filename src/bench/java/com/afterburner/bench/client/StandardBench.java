package com.afterburner.bench.client;

import com.afterburner.Afterburner;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.Reader;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

public final class StandardBench {
	private static final Path DIR = FabricLoader.getInstance().getGameDir().resolve("afterburner");

	private record Scene(String name, Vec3 from, Vec3 to, float pitch) {
		float yaw() {
			return (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
		}
	}

	private static final List<Scene> SCENES = List.of(
			new Scene("village", new Vec3(-960, 125, 80), new Vec3(-960, 125, 272), 35),
			new Scene("forest", new Vec3(-1100, 120, -560), new Vec3(-1100, 120, -368), 25),
			new Scene("ocean", new Vec3(-300, 85, -420), new Vec3(-300, 85, -228), 10),
			new Scene("mountain", new Vec3(560, 260, 860), new Vec3(752, 260, 860), 30));

	private static final double HITCH_FACTOR = 2.0;
	private static final double HITCH_MIN_MS = 1000.0 / 30;
	private static final double STUTTER_MS = 100;

	private static StandardBench instance;

	private enum Phase { TITLE, WORLD, TELEPORT, LOAD, HOLD, FLY, DONE }

	private final String label;
	private final int renderDistance;
	private final long seed;
	private final double flySeconds, holdSeconds;
	private final List<Scene> scenes = new ArrayList<>();
	private final boolean quit;

	private Phase phase = Phase.TITLE;
	private final long jvmStartMs = ManagementFactory.getRuntimeMXBean().getStartTime();
	private double toTitleS = -1, toWorldS = -1;
	private int scene;
	private long phaseStart, lastChange, lastCheck, lastFrame;
	private int lastLoaded = -1;
	private final List<Long> frames = new ArrayList<>();
	private final List<Long> starts = new ArrayList<>();
	private final JsonArray results = new JsonArray();
	private double terrainS;
	private long heapPeak;

	private StandardBench(Properties p) {
		label = p.getProperty("label", "run");
		renderDistance = Integer.parseInt(p.getProperty("renderDistance", "12"));
		seed = Long.parseLong(p.getProperty("seed", "1234"));
		flySeconds = Double.parseDouble(p.getProperty("seconds", "12"));
		holdSeconds = Double.parseDouble(p.getProperty("hold", "2"));
		quit = !"false".equals(p.getProperty("quit"));
		String only = p.getProperty("scenes", "");
		for (Scene s : SCENES) if (only.isBlank() || Arrays.asList(only.split(",")).contains(s.name)) scenes.add(s);
	}

	public static void init() {
		Path file = DIR.resolve("standardbench.properties");
		if (!Files.exists(file)) return;
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			p.load(r);
			boolean stale = Files.getLastModifiedTime(file).toMillis() < System.currentTimeMillis() - 15 * 60 * 1000;
			Files.delete(file);
			if (stale) {
				Afterburner.LOGGER.warn("Ignored an old standard benchmark request: {}", p);
				return;
			}
		} catch (IOException e) {
			Afterburner.LOGGER.warn("Couldn't read {}", file, e);
			return;
		}
		instance = new StandardBench(p);
		marker("start");
		try {
			Files.writeString(DIR.resolve("standardbench-pid.txt"), Long.toString(ProcessHandle.current().pid()));
		} catch (IOException ignored) {
		}
		Afterburner.LOGGER.info("Standard benchmark armed: {}", p);
	}

	public static boolean active() {
		return instance != null;
	}

	public static boolean busy() {
		return instance != null && instance.phase != Phase.DONE;
	}

	public static void onFrame(Minecraft mc) {
		if (instance != null) instance.frame(mc, System.nanoTime());
	}

	private double sinceLaunchS() {
		return (System.currentTimeMillis() - jvmStartMs) / 1000.0;
	}

	private void frame(Minecraft mc, long now) {
		long used = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
		if (used > heapPeak) heapPeak = used;
		switch (phase) {
			case TITLE -> {
				if (!(mc.gui.screen() instanceof TitleScreen) || mc.gui.overlay() != null) return;
				toTitleS = sinceLaunchS();
				mc.options.renderDistance().set(renderDistance);
				mc.options.simulationDistance().set(12);
				mc.options.enableVsync().set(false);
				mc.options.framerateLimit().set(260);
				mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
				mc.options.pauseOnLostFocus = false;
				mc.options.save();
				String world = "standardbench";
				LevelSettings settings = new LevelSettings(world, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true,
						WorldDataConfiguration.DEFAULT);
				WorldOptions options = new WorldOptions(seed, true, false);
				enter(Phase.WORLD, now);
				marker("world");
				mc.createWorldOpenFlows().createFreshLevel(world, settings, options, WorldPresets::createNormalWorldDimensions, mc.gui.screen());
			}
			case WORLD -> {
				if (!ready(mc, null, now)) return;
				toWorldS = (lastChange / 1e6 - now / 1e6) / 1000.0 + sinceLaunchS();
				MinecraftServer server = mc.getSingleplayerServer();
				if (server != null) {
					server.execute(() -> {
						var source = server.createCommandSourceStack().withSuppressedOutput();
						for (String c : List.of("time set noon", "weather clear 1000000", "gamerule advance_time false", "gamerule advance_weather false")) {
							server.getCommands().performPrefixedCommand(source, c);
						}
					});
				}
				teleport(mc, now);
			}
			case TELEPORT -> {
				Scene s = scenes.get(scene);
				if (mc.player != null && mc.player.position().distanceToSqr(s.from) < 4) {
					enter(Phase.LOAD, now);
					lastLoaded = -1;
				} else if (now - phaseStart > 10_000_000_000L) {
					teleport(mc, now);
				}
			}
			case LOAD -> {
				Scene s = scenes.get(scene);
				place(mc, s, 0);
				boolean timeout = now - phaseStart > 120_000_000_000L;
				if (!ready(mc, s.from, now) && !timeout) return;
				if (timeout) Afterburner.LOGGER.warn("Standard benchmark: {} never finished loading", s.name);
				terrainS = (Math.max(lastChange, phaseStart) - phaseStart) / 1e9;
				enter(Phase.HOLD, now);
				marker("hold-" + s.name);
			}
			case HOLD -> {
				Scene s = scenes.get(scene);
				place(mc, s, 0);
				if (now - phaseStart < holdSeconds * 1e9) return;
				enter(Phase.FLY, now);
				frames.clear();
				starts.clear();
				lastFrame = now;
				FrameSections.reset();
				FrameSections.measuring = true;
				FrameWaits.reset();
				FrameWaits.measuring = true;
				com.afterburner.client.render.UploadBudget.resetStats();
				marker("fly-" + s.name);
				place(mc, s, 0);
			}
			case FLY -> {
				Scene s = scenes.get(scene);
				frames.add(now - lastFrame);
				starts.add(lastFrame);
				lastFrame = now;
				double t = (now - phaseStart) / (flySeconds * 1e9);
				if (t < 1) {
					place(mc, s, t);
					return;
				}
				FrameSections.measuring = false;
				FrameWaits.measuring = false;
				results.add(sceneResult(s));
				if (++scene < scenes.size()) {
					teleport(mc, now);
				} else {
					finish(mc);
				}
			}
			case DONE -> {
			}
		}
	}

	private void enter(Phase p, long now) {
		phase = p;
		phaseStart = lastChange = lastCheck = now;
	}

	private void teleport(Minecraft mc, long now) {
		Scene s = scenes.get(scene);
		enter(Phase.TELEPORT, now);
		marker("load-" + s.name);
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null) return;
		server.execute(() -> {
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				p.teleportTo(s.from.x, s.from.y, s.from.z);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
			}
		});
	}

	private static void place(Minecraft mc, Scene s, double t) {
		if (mc.player == null) return;
		Vec3 at = s.from.lerp(s.to, t);
		mc.player.setDeltaMovement(Vec3.ZERO);
		mc.player.getAbilities().flying = true;
		mc.player.snapTo(at.x, at.y, at.z, s.yaw(), s.pitch);
		mc.player.yRotO = s.yaw();
		mc.player.xRotO = s.pitch;
	}

	private boolean ready(Minecraft mc, Vec3 at, long now) {
		if (now - lastCheck < 10_000_000L) return false;
		lastCheck = now;
		if (mc.level == null || mc.player == null || mc.gui.screen() != null || mc.gui.overlay() != null
				|| at != null && mc.player.position().distanceToSqr(at) > 4) {
			lastChange = now;
			lastLoaded = -1;
			return false;
		}
		int loaded = mc.level.getChunkSource().getLoadedChunksCount();
		if (loaded != lastLoaded || !mc.levelRenderer.hasRenderedAllSections() || !chunksAround(mc)) {
			lastLoaded = loaded;
			lastChange = now;
			return false;
		}
		return now - lastChange >= 1_000_000_000L;
	}

	private static boolean chunksAround(Minecraft mc) {
		int r = Math.max(1, mc.options.getEffectiveRenderDistance() - 1);
		var center = mc.player.chunkPosition();
		var chunks = mc.level.getChunkSource();
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz <= r * r && !chunks.hasChunk(center.x() + dx, center.z() + dz)) return false;
			}
		}
		return true;
	}

	private JsonObject sceneResult(Scene s) {
		long[] f = frames.stream().mapToLong(Long::longValue).toArray();
		long[] sorted = f.clone();
		Arrays.sort(sorted);
		long total = 0;
		for (long x : f) total += x;
		double medianMs = sorted[sorted.length / 2] / 1e6;
		double hitchMs = Math.max(HITCH_MIN_MS, HITCH_FACTOR * medianMs);
		int hitches = 0, stutters = 0;
		JsonArray hitchFrames = new JsonArray();
		for (int i = 0; i < f.length; i++) {
			long x = f[i];
			if (x / 1e6 >= hitchMs) {
				hitches++;
				String what = FrameSections.describe(starts.get(i), 10);
				if (hitchFrames.size() < 20) hitchFrames.add(String.format(java.util.Locale.ROOT, "%.1f ms frame %d of %d, %s", x / 1e6, i + 1, f.length,
						what == null ? "not profiled" : what));
			}
			if (x / 1e6 >= STUTTER_MS) stutters++;
		}
		JsonObject o = new JsonObject();
		o.addProperty("scene", s.name);
		o.addProperty("frames", f.length);
		o.addProperty("seconds", total / 1e9);
		o.addProperty("fps", f.length / (total / 1e9));
		o.addProperty("low1", slowestFps(sorted, 0.01));
		o.addProperty("low01", slowestFps(sorted, 0.001));
		o.addProperty("medianMs", medianMs);
		o.addProperty("p99Ms", sorted[Math.min(sorted.length - 1, (int) Math.ceil(sorted.length * 0.99) - 1)] / 1e6);
		o.addProperty("maxMs", sorted[sorted.length - 1] / 1e6);
		o.addProperty("hitches", hitches);
		o.addProperty("hitchesPerMin", hitches / (total / 6e10));
		o.addProperty("stutters", stutters);
		o.addProperty("terrainS", terrainS);
		o.add("hitchFrames", hitchFrames);
		JsonArray profile = new JsonArray();
		for (String line : FrameSections.lines()) profile.add(line);
		for (String line : FrameWaits.lines()) profile.add(line);
		o.add("profile", profile);
		o.addProperty("uploadMsPerFrame", com.afterburner.client.render.UploadBudget.uploadNanos / 1e6 / Math.max(1, com.afterburner.client.render.UploadBudget.frames));
		o.addProperty("uploadMaxMs", com.afterburner.client.render.UploadBudget.maxUploadNanos / 1e6);
		o.addProperty("uploadFramesHeld", com.afterburner.client.render.UploadBudget.framesHeld);
		o.addProperty("uploadMaxHeld", com.afterburner.client.render.UploadBudget.maxHeld);
		Afterburner.LOGGER.info("Standard benchmark {}: {}", s.name, o);
		return o;
	}

	private static double slowestFps(long[] sorted, double share) {
		int n = Math.max(1, (int) Math.ceil(sorted.length * share));
		long sum = 0;
		for (int i = sorted.length - n; i < sorted.length; i++) sum += sorted[i];
		return 1e9 / (sum / (double) n);
	}

	private void finish(Minecraft mc) {
		phase = Phase.DONE;
		marker("done");
		JsonObject o = new JsonObject();
		o.addProperty("label", label);
		o.addProperty("renderDistance", renderDistance);
		o.addProperty("window", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
		o.addProperty("toTitleS", toTitleS);
		o.addProperty("toWorldS", toWorldS);
		o.addProperty("heapPeakMb", heapPeak >> 20);
		o.addProperty("heapMaxMb", Runtime.getRuntime().maxMemory() >> 20);
		o.addProperty("mods", com.afterburner.bench.Reports.modsLine());
		o.add("scenes", results);
		try {
			Files.writeString(DIR.resolve("standardbench-results.jsonl"), o + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
					StandardOpenOption.APPEND);
		} catch (IOException e) {
			Afterburner.LOGGER.warn("Couldn't save the standard benchmark results", e);
		}
		Afterburner.LOGGER.info("Standard benchmark done: {}", o);
		instance = null;
		if (quit) mc.stop();
	}

	private static void marker(String name) {
		com.afterburner.bench.MixinClock.report(name);
		if (GpuMemoryLog.ENABLED) GpuMemoryLog.dump(DIR.resolve("gpumem-" + name + ".txt"));
		try {
			Files.writeString(DIR.resolve("standardbench-phase.txt"), name);
		} catch (IOException ignored) {
		}
	}
}
