package com.afterburner.labs.shaderpack.game;

import com.afterburner.client.render.TerrainExtras;
import com.afterburner.labs.lod.Lod;
import com.afterburner.labs.mixin.shader.LevelRendererAccessor;
import com.afterburner.labs.shaderpack.PackFiles;
import com.afterburner.labs.shaderpack.PackLoader;
import com.afterburner.labs.shaderpack.PackMacros;
import com.afterburner.labs.shaderpack.PackOptions;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlUtil;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Shaderpacks {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("afterburner-shaders.properties");

	public enum Upscale {
		OFF("off", 1.0F),
		ULTRA_QUALITY("ultra_quality", 1.0F / 1.3F),
		QUALITY("quality", 1.0F / 1.5F),
		BALANCED("balanced", 1.0F / 1.7F),
		PERFORMANCE("performance", 0.5F);

		public final String id;
		public final float scale;

		Upscale(String id, float scale) {
			this.id = id;
			this.scale = scale;
		}

		static Upscale of(String id) {
			for (Upscale u : values()) if (u.id.equals(id)) return u;
			return OFF;
		}
	}

	public enum ShadowUpdates {
		SMART("smart"),
		WHEN_NEEDED("when_needed"),
		EVERY_FRAME("every_frame");

		public final String id;

		ShadowUpdates(String id) {
			this.id = id;
		}

		static ShadowUpdates of(String id) {
			for (ShadowUpdates u : values()) if (u.id.equals(id)) return u;
			return SMART;
		}
	}

	private static final Properties SAVED = readConfig();
	private static String selected = SAVED.getProperty("pack", "").strip();
	private static Upscale upscale = Upscale.of(SAVED.getProperty("upscale", "off").strip());
	private static ShadowUpdates shadowUpdates = ShadowUpdates.of(SAVED.getProperty("shadowUpdates", "smart").strip());
	private static @Nullable PackRenderer renderer;
	private static int @Nullable [] blockIds;
	private static @Nullable PackRenderer retired;
	private static String loadedFor = "";
	private static String drawnFor = "";
	private static @Nullable CompletableFuture<Prepared> preparing;
	private static boolean hideFabulous;

	public enum SkyStage {
		NONE("NONE"),
		SKY("SKY"),
		STARS("STARS"),
		SUNSET("SUNSET"),
		SUN("SUN"),
		MOON("MOON"),
		CUSTOM("CUSTOM_SKY"),
		VOID("VOID");

		final String stage;

		SkyStage(String stage) {
			this.stage = stage;
		}
	}

	public enum Phase {
		NONE,
		SKY,
		TERRAIN,
		ENTITIES,
		BLOCK_ENTITIES,
		TRANSLUCENT,
		PARTICLES,
		CLOUDS,
		WEATHER,
		HAND;

		static @Nullable Phase of(String section) {
			return switch (section) {
				case "sky" -> SKY;
				case "fog", "terrain_setup", "compile_sections", "terrain" -> TERRAIN;
				case "entities" -> ENTITIES;
				case "blockentities", "destroyProgress", "outline" -> BLOCK_ENTITIES;
				case "translucent", "string" -> TRANSLUCENT;
				case "particles" -> PARTICLES;
				case "clouds" -> CLOUDS;
				case "weather" -> WEATHER;
				default -> null;
			};
		}
	}

	private Shaderpacks() {
	}

	public static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
	}

	public static List<String> available() {
		List<String> out = new ArrayList<>();
		try (Stream<Path> files = Files.list(folder())) {
			files.sorted().forEach(p -> {
				String name = p.getFileName().toString();
				if (name.toLowerCase().endsWith(".zip") || Files.isDirectory(p.resolve("shaders"))) out.add(name);
			});
		} catch (IOException e) {
		}
		return out;
	}

	public static String selected() {
		return selected;
	}

	public static void select(String name) {
		selected = name;
		loadedFor = "\0";
		save();
	}

	public static void reload() {
		loadedFor = "\0";
	}

	public static Path optionsFile(String pack) {
		return folder().resolve(pack + ".txt");
	}

	public static PackOptions options(String pack) throws IOException {
		try (PackFiles files = PackFiles.open(folder().resolve(pack))) {
			return PackOptions.read(files, macros(Minecraft.getInstance(), farTerrain(files)));
		}
	}

	private static Map<String, String> macros(Minecraft mc, boolean farTerrain) {
		return macros(GlUtil.getVendor(), GlUtil.getRenderer(), mc.options.mipmapLevels().get(), PackStorage.supported(), farTerrain);
	}

	private static Map<String, String> macros(String vendor, String gpu, int mipmaps, boolean storage, boolean farTerrain) {
		Map<String, String> macros = PackMacros.of(vendor, gpu, mipmaps);
		if (storage) PackMacros.addIris(macros);
		if (farTerrain) PackMacros.addFarTerrain(macros);
		PackMacros.addBiomes(macros, PackBiomes.names());
		return macros;
	}

	private static boolean farTerrain(PackFiles files) throws IOException {
		if (!Lod.forPacks()) return false;
		for (String file : files.list()) {
			if (file.endsWith("/dh_terrain.fsh") || file.endsWith("/dh_terrain.vsh")) return true;
		}
		return false;
	}

	public static Upscale upscale() {
		return upscale;
	}

	public static void setUpscale(Upscale value) {
		upscale = value;
		save();
	}

	public static ShadowUpdates shadowUpdates() {
		return shadowUpdates;
	}

	public static void setShadowUpdates(ShadowUpdates value) {
		shadowUpdates = value;
		save();
	}

	private static void save() {
		Properties p = new Properties();
		p.setProperty("pack", selected);
		p.setProperty("upscale", upscale.id);
		p.setProperty("shadowUpdates", shadowUpdates.id);
		try (Writer out = Files.newBufferedWriter(CONFIG, StandardCharsets.UTF_8)) {
			p.store(out, "Afterburner shader pack: pack is a file name in .minecraft/shaderpacks, or empty for none; "
				+ "upscale is off, ultra_quality, quality, balanced or performance (FSR 1); "
				+ "shadowUpdates is smart, when_needed or every_frame");
		} catch (IOException e) {
			LOGGER.warn("[Afterburner] Couldn't save {}: {}", CONFIG, e.toString());
		}
	}

	private static Properties readConfig() {
		Properties p = new Properties();
		if (!Files.exists(CONFIG)) return p;
		try (Reader in = Files.newBufferedReader(CONFIG, StandardCharsets.UTF_8)) {
			p.load(in);
		} catch (IOException | IllegalArgumentException e) {
			return new Properties();
		}
		return p;
	}

	public static boolean active() {
		return renderer != null;
	}

	public static boolean drawsWorld(Minecraft mc) {
		return renderer != null;
	}

	private static String key(Minecraft mc) {
		if (mc.level == null || selected.isEmpty()) return "";
		return selected + "|" + mc.level.dimension().location() + (Lod.forPacks() ? "|far" : "");
	}

	public static boolean drawsFarTerrain() {
		PackRenderer r = renderer;
		return r != null && r.drawsFarTerrain();
	}

	public static @Nullable Matrix4fc farTerrainProjection() {
		PackRenderer r = renderer;
		return r != null ? r.farTerrainProjection() : null;
	}

	private record Prepared(String key, String pack, String dimension, @Nullable PackFiles files, PackLoader.@Nullable Loaded loaded,
			@Nullable Throwable error, long started, long readNanos) {
		void discard() {
			closeQuietly(files);
		}
	}

	private static void closeQuietly(@Nullable PackFiles files) {
		if (files == null) return;
		try {
			files.close();
		} catch (Exception ignored) {
		}
	}

	private static void load(Minecraft mc, String key, String dimension) {
		cancelPreparing();
		if (FabricLoader.getInstance().isModLoaded("iris") || FabricLoader.getInstance().isModLoaded("sodium")) {
			close();
			message(mc, "Afterburner's shader packs are off while Sodium or Iris is installed (use Iris's shader packs instead)");
			return;
		}
		if (renderer != null && !sameDrawing(key)) close();
		String pack = selected;
		Path path = folder().resolve(pack);
		String vendor = GlUtil.getVendor(), gpu = GlUtil.getRenderer();
		boolean storage = PackStorage.supported();
		int mipmaps = mc.options.mipmapLevels().get();
		long start = System.nanoTime();
		preparing = CompletableFuture.supplyAsync(() -> {
			PackFiles files = null;
			try {
				files = PackFiles.open(path);
				Map<String, String> macros = macros(vendor, gpu, mipmaps, storage, farTerrain(files));
				Map<String, String> chosen = PackOptions.readValues(optionsFile(pack));
				if (!chosen.isEmpty()) files.rewriteWith(PackOptions.read(files, macros).rewriter(chosen));
				PackLoader.Loaded loaded = PackLoader.load(files, dimension, macros, PackMacros.addBiomes(new HashMap<>(), PackBiomes.names()));
				return new Prepared(key, pack, dimension, files, loaded, null, start, System.nanoTime() - start);
			} catch (Exception | LinkageError e) {
				closeQuietly(files);
				return new Prepared(key, pack, dimension, null, null, e, start, 0);
			}
		}, Util.backgroundExecutor());
	}

	private static boolean sameDrawing(String key) {
		return key.equals(drawnFor);
	}

	private static void cancelPreparing() {
		CompletableFuture<Prepared> old = preparing;
		preparing = null;
		if (old != null) old.thenAccept(Prepared::discard);
	}

	private static void takePrepared(Minecraft mc) {
		CompletableFuture<Prepared> ready = preparing;
		if (ready == null || !ready.isDone()) return;
		preparing = null;
		Prepared p = ready.join();
		if (!p.key.equals(loadedFor)) {
			p.discard();
			return;
		}
		close();
		if (p.error != null) {
			LOGGER.error("[Afterburner] Couldn't load shader pack {}", p.pack, p.error);
			message(mc, "Couldn't load shader pack " + p.pack + ": " + p.error.getMessage());
			return;
		}
		long made = System.nanoTime();
		try {
			List<String> warnings = new ArrayList<>(p.loaded.warnings);
			renderer = new PackRenderer(p.pack, p.loaded, p.files, warnings);
			blockIds = BlockIdTable.of(p.loaded.blockIds);
			drawnFor = p.key;
			for (String w : warnings) LOGGER.warn("[Afterburner] {}: {}", p.pack, w);
			LOGGER.info("[Afterburner] Shader pack {} loaded for {} in {} ms ({} ms read in the background, {} ms made on the render thread)",
					p.pack, p.dimension, (System.nanoTime() - p.started) / 1_000_000, p.readNanos / 1_000_000, (System.nanoTime() - made) / 1_000_000);
		} catch (Exception | LinkageError e) {
			LOGGER.error("[Afterburner] Couldn't load shader pack {}", p.pack, e);
			close();
			message(mc, "Couldn't load shader pack " + p.pack + ": " + e.getMessage());
		} finally {
			p.discard();
		}
	}

	private static void close() {
		if (renderer != null) {
			try {
				renderer.close();
			} catch (RuntimeException e) {
				LOGGER.warn("[Afterburner] Closing shader pack", e);
			}
			renderer = null;
		}
		blockIds = null;
	}

	private static void fail(String where, Throwable t) {
		LOGGER.error("[Afterburner] Shader pack {} failed in {}, turning it off", selected, where, t);
		if (retired == null) retired = renderer;
		else close();
		renderer = null;
		blockIds = null;
		message(Minecraft.getInstance(), "Shader pack " + selected + " stopped working (" + t + "), it's off until you choose it again");
	}

	private static void message(Minecraft mc, String text) {
		try {
			mc.gui.getChat().addMessage(Component.literal("[Afterburner] " + text));
		} catch (RuntimeException e) {
		}
	}

	public static boolean beginLevel(Minecraft mc, DeltaTracker delta, Matrix4fc view, Matrix4fc projection) {
		if (retired != null) {
			PackRenderer old = retired;
			retired = null;
			try {
				old.close();
			} catch (RuntimeException e) {
				LOGGER.warn("[Afterburner] Closing shader pack", e);
			}
		}
		String key = key(mc);
		if (!key.equals(loadedFor)) {
			loadedFor = key;
			if (key.isEmpty()) {
				cancelPreparing();
				close();
			} else {
				load(mc, key, mc.level.dimension().location().toString());
			}
		}
		takePrepared(mc);
		boolean hid = hideFabulous;
		hideFabulous = renderer != null;
		TerrainExtras.use(renderer != null ? blockIds : null);
		if (hid && !hideFabulous && Minecraft.useShaderTransparency() && mc.levelRenderer.getTranslucentTarget() == null) {
			((LevelRendererAccessor) mc.levelRenderer).afterburner$initTransparency();
		}
		PackRenderer r = renderer;
		if (r == null) return false;
		try {
			r.beginFrame(mc, delta, view, projection);
			return true;
		} catch (RuntimeException e) {
			fail("the frame's start", e);
			return false;
		}
	}

	public static void section(String name) {
		PackRenderer r = renderer;
		if (r == null || !r.frameStarted()) return;
		Phase phase = Phase.of(name);
		if (phase == null) return;
		try {
			r.phase(phase);
		} catch (RuntimeException e) {
			fail(phase == Phase.TRANSLUCENT ? "deferred" : "the world's " + name, e);
		}
	}

	public static void skyStage(SkyStage stage) {
		PackRenderer r = renderer;
		if (r != null) r.sky(stage);
	}

	public static boolean bindFramebuffer(int target, int id) {
		PackRenderer r = renderer;
		if (r == null) return false;
		try {
			return r.redirect(target, id);
		} catch (RuntimeException e) {
			fail("a world pass", e);
			return false;
		}
	}

	public static void bound(RenderTarget target) {
		PackRenderer r = renderer;
		if (r != null) r.bound(target);
	}

	public static void applying() {
		PackRenderer.unapply();
	}

	public static void applied(ShaderInstance shader) {
		PackRenderer r = renderer;
		if (r == null) return;
		try {
			r.applied(shader);
		} catch (RuntimeException e) {
			fail("a shader", e);
		}
	}

	public static void farTerrain() {
		PackRenderer r = renderer;
		if (r == null) return;
		try {
			r.drawFarTerrain();
		} catch (RuntimeException e) {
			fail("the far terrain", e);
		}
	}

	public static boolean beforeHand() {
		PackRenderer r = renderer;
		if (r == null || !r.frameStarted()) return false;
		try {
			r.phase(Phase.HAND);
			return true;
		} catch (RuntimeException e) {
			fail("the hand", e);
			return false;
		}
	}

	public static boolean handDrawn() {
		PackRenderer r = renderer;
		return r != null && r.frameStarted() && r.handDrawn();
	}

	public static void finish(Minecraft mc) {
		PackRenderer r = renderer;
		if (r == null || !r.frameStarted()) return;
		try {
			r.finish(mc);
		} catch (RuntimeException e) {
			fail("composite", e);
		}
	}

	public static boolean hidesFabulous() {
		return hideFabulous;
	}

	public static boolean movesBob(Minecraft mc) {
		return drawsWorld(mc);
	}
}
