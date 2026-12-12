package com.afterburner.labs.shaderpack.game;

import com.afterburner.Mobile;
import com.afterburner.labs.lod.Lod;
import com.afterburner.client.mixin.memory.PipelineCacheAccessor;
import com.afterburner.client.mixin.memory.RenderSystemAccessor;
import com.afterburner.client.render.TerrainExtras;
import com.afterburner.labs.shaderpack.PackErrors;
import com.afterburner.labs.shaderpack.PackFiles;
import com.afterburner.labs.shaderpack.PackLoader;
import com.afterburner.labs.shaderpack.PackOptions;
import com.afterburner.labs.shaderpack.PackMacros;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Shaderpacks {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final boolean GLOWING = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.packGlowing"));
	private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("afterburner-shaders.properties");
	private static final Map<CompiledRenderPipeline, RenderPipeline> SOURCES = new Reference2ReferenceOpenHashMap<>();
	private static final Set<CompiledRenderPipeline> UNKNOWN = Collections.newSetFromMap(new IdentityHashMap<>());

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

	public enum UpscaleFilter {
		FAST("fast"),
		FSR("fsr");

		public final String id;

		UpscaleFilter(String id) {
			this.id = id;
		}

		static UpscaleFilter of(String id) {
			for (UpscaleFilter f : values()) if (f.id.equals(id)) return f;
			return FAST;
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
	private static boolean weakGpu = flag("weakGpu", Mobile.ACTIVE);
	private static String weakPrevUpscale = SAVED.getProperty("weakGpu.prevUpscale", weakGpu && !SAVED.containsKey("upscale") ? "off" : "").strip();
	private static String weakPrevFilter = SAVED.getProperty("weakGpu.prevFilter", "").strip();
	private static Upscale upscale = Upscale.of(SAVED.getProperty("upscale", weakGpu ? "balanced" : "off").strip());
	private static UpscaleFilter upscaleFilter = UpscaleFilter.of(SAVED.getProperty("upscaleFilter", "fast").strip());
	private static ShadowUpdates shadowUpdates = ShadowUpdates.of(SAVED.getProperty("shadowUpdates", "smart").strip());
	private static boolean earlyDepth = flag("earlyDepth", true);
	private static boolean cheapCopies = flag("cheapCopies", true);
	private static @Nullable PackRenderer renderer;
	private static int @Nullable [] blockIds;
	private static boolean wideTerrain, separateAo;
	private static boolean unshaded;
	private static @Nullable PackRenderer retired;
	private static String loadedFor = "";
	private static PackPass.@Nullable Kind pendingKind;
	private static SkyStage skyStage = SkyStage.NONE;

	public enum SkyStage {
		NONE("NONE"),
		SUN("SUN"),
		MOON("MOON"),
		CUSTOM("CUSTOM_SKY"),
		VOID("VOID");

		final String stage;

		SkyStage(String stage) {
			this.stage = stage;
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
		DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
		Map<String, String> macros = PackMacros.of(device.vendorName(), device.name(), mc.options.mipmapLevels().get());
		if (device.backendName().equals("OpenGL")) PackMacros.addIris(macros, PackStorage.supported());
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

	public static UpscaleFilter upscaleFilter() {
		return upscaleFilter;
	}

	public static void setUpscaleFilter(UpscaleFilter value) {
		upscaleFilter = value;
		save();
	}

	public static ShadowUpdates shadowUpdates() {
		return shadowUpdates;
	}

	public static void setShadowUpdates(ShadowUpdates value) {
		shadowUpdates = value;
		save();
	}

	private static boolean flag(String key, boolean fallback) {
		String property = System.getProperty("afterburner." + key);
		if (property != null) return !"false".equalsIgnoreCase(property.strip());
		return !"false".equalsIgnoreCase(SAVED.getProperty(key, String.valueOf(fallback)).strip());
	}

	public static boolean earlyDepth() {
		return earlyDepth;
	}

	public static void setEarlyDepth(boolean value) {
		earlyDepth = value;
		save();
		reload();
	}

	public static boolean cheapCopies() {
		return cheapCopies;
	}

	public static void setCheapCopies(boolean value) {
		cheapCopies = value;
		save();
		reload();
	}

	public static boolean weakGpu() {
		return weakGpu;
	}

	public static void setWeakGpu(boolean on) {
		if (on == weakGpu) return;
		weakGpu = on;
		if (on) {
			weakPrevUpscale = upscale == Upscale.OFF ? Upscale.OFF.id : "";
			weakPrevFilter = upscaleFilter == UpscaleFilter.FSR ? UpscaleFilter.FSR.id : "";
			if (upscale == Upscale.OFF) upscale = Upscale.BALANCED;
			if (upscaleFilter == UpscaleFilter.FSR) upscaleFilter = UpscaleFilter.FAST;
			if (!selected.isEmpty()) {
				try {
					applyWeakOptions(selected, options(selected));
				} catch (IOException | RuntimeException e) {
					LOGGER.warn("[Afterburner] Weak GPU preset: couldn't set the options of {}: {}", selected, e.toString());
				}
			}
		} else {
			if (!weakPrevUpscale.isEmpty() && upscale == Upscale.BALANCED) upscale = Upscale.of(weakPrevUpscale);
			if (!weakPrevFilter.isEmpty() && upscaleFilter == UpscaleFilter.FAST) upscaleFilter = UpscaleFilter.of(weakPrevFilter);
			weakPrevUpscale = "";
			weakPrevFilter = "";
			undoWeakOptions();
		}
		save();
		reload();
	}

	private static Path weakUndoFile(String pack) {
		return folder().resolve(pack + ".weak-gpu-undo");
	}

	public static @Nullable String lowProfile(PackOptions options) {
		for (String wanted : new String[] {"LOW", "LITE", "LIGHT", "PERFORMANCE", "FAST", "VERYLOW", "VERY_LOW", "MINIMUM", "POTATO"}) {
			for (String name : options.profiles.keySet()) if (name.equalsIgnoreCase(wanted)) return name;
		}
		return null;
	}

	static void applyWeakOptions(String pack, PackOptions options) throws IOException {
		Path file = optionsFile(pack);
		Map<String, String> before = PackOptions.readValues(file);
		Map<String, String> values = new HashMap<>(before);
		String low = lowProfile(options);
		if (low != null) options.applyProfile(low, values);
		PackOptions.Option aniso = options.options.get("ANISOTROPIC_FILTER");
		if (aniso != null && aniso.values.contains("0")) PackOptions.set(aniso, "0", values);
		Set<String> names = new TreeSet<>(before.keySet());
		names.addAll(values.keySet());
		StringBuilder undo = new StringBuilder();
		for (String name : names) {
			String was = before.getOrDefault(name, "");
			String now = values.getOrDefault(name, "");
			if (!was.equals(now)) undo.append(name).append('\t').append(was).append('\t').append(now).append('\n');
		}
		Files.writeString(weakUndoFile(pack), undo.toString(), StandardCharsets.UTF_8);
		PackOptions.writeValues(file, values);
	}

	private static void undoWeakOptions() {
		List<String> notes = new ArrayList<>();
		try (Stream<Path> files = Files.list(folder())) {
			files.forEach(p -> {
				String name = p.getFileName().toString();
				if (name.endsWith(".weak-gpu-undo")) notes.add(name.substring(0, name.length() - ".weak-gpu-undo".length()));
			});
		} catch (IOException e) {
			return;
		}
		for (String pack : notes) {
			try {
				Path file = optionsFile(pack);
				Map<String, String> values = PackOptions.readValues(file);
				for (String line : Files.readAllLines(weakUndoFile(pack), StandardCharsets.UTF_8)) {
					String[] parts = line.split("\t", -1);
					if (parts.length != 3) continue;
					if (!values.getOrDefault(parts[0], "").equals(parts[2])) continue;
					if (parts[1].isEmpty()) values.remove(parts[0]);
					else values.put(parts[0], parts[1]);
				}
				PackOptions.writeValues(file, values);
				Files.deleteIfExists(weakUndoFile(pack));
			} catch (IOException | RuntimeException e) {
				LOGGER.warn("[Afterburner] Weak GPU preset: couldn't put back the options of {}: {}", pack, e.toString());
			}
		}
	}

	private static void save() {
		Properties p = new Properties();
		p.setProperty("pack", selected);
		p.setProperty("weakGpu", String.valueOf(weakGpu));
		p.setProperty("weakGpu.prevUpscale", weakPrevUpscale);
		p.setProperty("weakGpu.prevFilter", weakPrevFilter);
		p.setProperty("earlyDepth", String.valueOf(earlyDepth));
		p.setProperty("cheapCopies", String.valueOf(cheapCopies));
		p.setProperty("upscale", upscale.id);
		p.setProperty("upscaleFilter", upscaleFilter.id);
		p.setProperty("shadowUpdates", shadowUpdates.id);
		try (Writer out = Files.newBufferedWriter(CONFIG, StandardCharsets.UTF_8)) {
			p.store(out, "Afterburner shader pack: pack is a file name in .minecraft/shaderpacks, or empty for none; "
				+ "upscale is off, ultra_quality, quality, balanced or performance; upscaleFilter is fast or fsr; "
				+ "shadowUpdates is smart, when_needed or every_frame; earlyDepth and cheapCopies are true or false (lossless speedups); "
				+ "weakGpu is the weak GPU preset (true or false, true on phones until turned off)");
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

	static @Nullable PackRenderer packRenderer() {
		return renderer;
	}

	public static boolean active() {
		return renderer != null;
	}

	public static boolean drawsWorld(Minecraft mc) {
		if (renderer != null) return true;
		String key = key(mc);
		return !key.isEmpty() && !key.equals(loadedFor);
	}

	private static String key(Minecraft mc) {
		if (mc.level == null || selected.isEmpty()) return "";
		return selected + "|" + mc.level.dimension().identifier() + (Lod.forPacks() ? "|far" : "");
	}

	public static boolean drawsFarTerrain() {
		PackRenderer r = renderer;
		return r != null && r.drawsFarTerrain();
	}

	public static @Nullable Matrix4fc farTerrainProjection() {
		PackRenderer r = renderer;
		return r != null ? r.farTerrainProjection() : null;
	}

	private static void load(Minecraft mc, String dimension) {
		close();
		PackErrors.clear();
		if (FabricLoader.getInstance().isModLoaded("iris") || FabricLoader.getInstance().isModLoaded("sodium")) {
			message(mc, "Afterburner's shader packs are off while Sodium or Iris is installed (use Iris's shader packs instead)");
			return;
		}
		DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
		if (!device.backendName().equals("OpenGL")) {
			message(mc, "Shader packs need the OpenGL renderer for now (this is " + device.backendName() + ")");
			return;
		}
		Path path = folder().resolve(selected);
		long start = System.nanoTime();
		try (PackFiles files = PackFiles.open(path)) {
			Map<String, String> macros = macros(mc, farTerrain(files));
			if (weakGpu && !Files.exists(optionsFile(selected)) && !Files.exists(weakUndoFile(selected))) {
				try {
					applyWeakOptions(selected, PackOptions.read(files, macros));
				} catch (IOException | RuntimeException e) {
					LOGGER.warn("[Afterburner] Weak GPU preset: couldn't set the options of {}: {}", selected, e.toString());
				}
			}
			Map<String, String> chosen = PackOptions.readValues(optionsFile(selected));
			if (!chosen.isEmpty()) files.rewriteWith(PackOptions.read(files, macros).rewriter(chosen));
			PackLoader.Loaded loaded = PackLoader.load(files, dimension, macros, PackMacros.addBiomes(new HashMap<>(), PackBiomes.names()));
			List<String> warnings = new ArrayList<>(loaded.warnings);
			renderer = new PackRenderer(selected, loaded, files, warnings);
			blockIds = BlockIdTable.of(loaded.blockIds);
			PackToggles.Values toggles = PackToggles.of(loaded);
			separateAo = toggles.separateAo();
			unshaded = !toggles.directionalShading();
			wideTerrain = separateAo || loaded.emissionAttribute;
			PackIds.use(loaded, blockIds);
			for (String w : warnings) LOGGER.warn("[Afterburner] {}: {}", selected, w);
			LOGGER.info("[Afterburner] Shader pack {} loaded for {} in {} ms", selected, dimension, (System.nanoTime() - start) / 1_000_000);
		} catch (Exception | LinkageError e) {
			LOGGER.error("[Afterburner] Couldn't load shader pack {}", selected, e);
			close();
			PackErrors.report(null, selected, 0, "Couldn't load: " + e);
			message(mc, "Couldn't load shader pack " + selected + ": " + e.getMessage());
		}
	}

	private static final boolean PARTICLE_ORDER = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.particleOrder"));

	public static PackToggles.Particles particleOrder() {
		PackRenderer r = renderer;
		return r != null && PARTICLE_ORDER ? PackToggles.of(r.pack).particles() : PackToggles.Particles.UNSET;
	}

	public static PackLoader.@Nullable Loaded loaded() {
		return renderer != null ? renderer.pack : null;
	}

	private static void close() {
		PackClouds.reset();
		if (renderer != null) {
			try {
				renderer.close();
			} catch (RuntimeException e) {
				LOGGER.warn("[Afterburner] Closing shader pack", e);
			}
			renderer = null;
		}
		blockIds = null;
		PackIds.use(null, null);
	}

	private static void fail(String where, Throwable t) {
		LOGGER.error("[Afterburner] Shader pack {} failed in {}, turning it off", selected, where, t);
		if (retired == null) retired = renderer;
		else close();
		renderer = null;
		blockIds = null;
		PackIds.use(null, null);
		message(Minecraft.getInstance(), "Shader pack " + selected + " stopped working (" + t + "), it's off until you choose it again");
	}

	private static void message(Minecraft mc, String text) {
		try {
			mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[Afterburner] " + text));
		} catch (RuntimeException e) {
		}
	}

	public static void beginFrame(Minecraft mc, CameraRenderState camera, Matrix4fc projection) {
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
			if (key.isEmpty()) close();
			else load(mc, mc.level.dimension().identifier().toString());
		}
		TerrainExtras.use(renderer != null ? blockIds : null, wideTerrain, separateAo, unshaded);
		PackRenderer r = renderer;
		if (r == null) return;
		try {
			r.beginFrame(mc, camera, projection);
		} catch (RuntimeException e) {
			fail("the frame's start", e);
		}
	}

	public static RenderPassDescriptor redirect(RenderPassDescriptor descriptor) {
		pendingKind = null;
		PackRenderer r = renderer;
		if (r == null || !r.frameStarted() || descriptor.colorAttachments().isEmpty()) return descriptor;
		var first = descriptor.colorAttachments().getFirst();
		if (first == null) return descriptor;
		if (GLOWING && descriptor.label().get().equals("Outline") && r.pack.get("gbuffers_entities_glowing") != null) {
			pendingKind = PackPass.Kind.OUTLINE;
			return descriptor;
		}
		var mainColor = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView();
		if (first.textureView() != mainColor) return descriptor;
		PackPass.Kind kind = switch (descriptor.label().get()) {
			case "Sky" -> PackPass.Kind.SKY;
			case "Main" -> PackPass.Kind.WORLD;
			case "Item in hand" -> r.handKind();
			default -> null;
		};
		if (kind == null) return descriptor;
		try {
			RenderPassDescriptor redirected = r.redirect(descriptor, kind);
			pendingKind = kind;
			return redirected;
		} catch (RuntimeException e) {
			fail("a world pass", e);
			return descriptor;
		}
	}

	public static void opened(RenderPass pass) {
		PackPass.Kind kind = pendingKind;
		pendingKind = null;
		if (kind == null || !(pass instanceof PackPass packPass)) return;
		packPass.afterburner$setPackKind(kind);
		PackRenderer r = renderer;
		if (r != null) r.bindWorld(pass, kind);
	}

	public static @Nullable CompiledRenderPipeline pipelineFor(CompiledRenderPipeline pipeline, PackPass.Kind kind) {
		PackRenderer r = renderer;
		if (r == null) return null;
		if (r.pipelines.isOurs(pipeline)) return pipeline;
		RenderPipeline source = sourceOf(pipeline);
		if (source == null) return null;
		try {
			return r.pipelines.world(source, kind);
		} catch (RuntimeException e) {
			fail("a pipeline", e);
			return null;
		}
	}

	public static void skyStage(SkyStage stage) {
		skyStage = stage;
	}

	public static void drawStage(RenderPass pass, CompiledRenderPipeline pipeline, PackPass.Kind kind) {
		PackRenderer r = renderer;
		if (r == null) return;
		try {
			r.bindStage(pass, sourceOf(pipeline), kind, skyStage);
		} catch (RuntimeException e) {
			fail("a draw's render stage", e);
		}
	}

	public static @Nullable GpuSampler sampler(String name, @Nullable GpuSampler sampler) {
		if (sampler == null || sampler.getMagFilter() != FilterMode.LINEAR || !(name.equals("Sampler0") || name.equals("Sampler1"))) return sampler;
		return RenderSystem.getSamplerCache().getSampler(sampler.getAddressModeU(), sampler.getAddressModeV(), FilterMode.NEAREST, FilterMode.NEAREST,
			sampler.getMaxLod().isEmpty());
	}

	public static void remember(Object pipeline, Object compiled) {
		if (pipeline instanceof RenderPipeline p && compiled instanceof CompiledRenderPipeline c) SOURCES.put(c, p);
	}

	public static void forgetPipelines(Collection<CompiledRenderPipeline> compiled) {
		for (CompiledRenderPipeline c : compiled) SOURCES.remove(c);
	}

	private static @Nullable RenderPipeline sourceOf(CompiledRenderPipeline compiled) {
		RenderPipeline source = SOURCES.get(compiled);
		if (source != null) return source;
		try {
			PipelineCache cache = RenderSystemAccessor.afterburner$currentPipelineCache();
			if (cache != null) {
				for (Map.Entry<RenderPipeline, CompiledRenderPipeline> e : ((PipelineCacheAccessor) cache).afterburner$cache().entrySet()) {
					if (e.getValue() == compiled) {
						SOURCES.put(compiled, e.getKey());
						return e.getKey();
					}
				}
			}
		} catch (RuntimeException | LinkageError e) {
		}
		if (UNKNOWN.add(compiled)) {
			LOGGER.warn("[Afterburner] Shader pack: the pipeline {} isn't one the game's shader cache holds; what it draws is left out",
				compiled instanceof FrontendRenderPipeline f ? f.name() : compiled);
		}
		return null;
	}

	public static void beforeTranslucents(RenderPass main) {
		PackRenderer r = renderer;
		if (r == null || !(main instanceof PackPass p) || p.afterburner$packKind() != PackPass.Kind.WORLD) return;
		try {
			r.beforeTranslucents(main);
		} catch (RuntimeException e) {
			fail("deferred", e);
		}
	}

	public static double entityShadowRange() {
		PackRenderer r = renderer;
		return r != null ? r.entityShadowRange() : 0.0;
	}

	public static void entityShadows(FeatureRenderDispatcher.PreparedFrame features) {
		PackRenderer r = renderer;
		if (r == null) return;
		try {
			r.entityShadows(features);
		} catch (RuntimeException e) {
			fail("entity shadows", e);
		}
	}

	public static boolean handDrawn() {
		PackRenderer r = renderer;
		return r != null && r.frameStarted() && r.handDrawn();
	}

	public static void afterHand(Minecraft mc) {
		PackRenderer r = renderer;
		if (r == null) return;
		try {
			r.finish(mc);
		} catch (RuntimeException e) {
			fail("composite", e);
		}
	}
}
