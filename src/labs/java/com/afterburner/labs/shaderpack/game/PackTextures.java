package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.GlslTranslator;
import com.afterburner.labs.shaderpack.PackFiles;
import com.afterburner.labs.shaderpack.PackProperties;
import com.afterburner.labs.shaderpack.TranslateTarget;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;

final class PackTextures implements AutoCloseable {
	record Bound(GpuTextureView view, GpuSampler sampler) {}

	static final boolean CUSTOM_TEXTURES = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.customTextures"));
	static final String LIGHTMAP = "minecraft:dynamic/lightmap_1";
	private static final String LIGHTMAP_OLD = "minecraft:dynamic/light_map_1";
	static final int FIRST_RAW_UNIT = 64, RAW_UNITS = 16;
	private static final Pattern GAME_TEXTURE = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

	private record Live(@Nullable Identifier id) {}

	private record Cached(GpuTextureView[] views, Map<String, Bound> map) {}

	private record Meta(boolean blur, boolean clamp) {}

	private record Raw(int target, int id) {}

	private record RawUnit(int unit, int target) {}

	private final List<GpuTexture> textures = new ArrayList<>();
	private final List<GpuTextureView> views = new ArrayList<>();
	private final Map<String, Map<String, Bound>> custom = new HashMap<>();
	private final Map<String, Bound> global = new HashMap<>();
	private final Map<String, Live> live = new HashMap<>();
	private final Map<String, Cached> merged = new HashMap<>();
	private final Map<String, Map<String, Raw>> raw = new HashMap<>();
	private final Map<String, RawUnit> rawUnits = new LinkedHashMap<>();
	private final List<Integer> rawTextures = new ArrayList<>();
	private final int firstRawUnit;
	private final int rawUnitCount;
	private @Nullable String rawBound;
	final Bound white;
	final Bound black;
	final Bound noShadow;
	final Bound noise;
	final Bound flatNormals;

	PackTextures(PackFiles files, PackProperties properties, List<String> warnings) {
		this(files, properties, Map.of(), warnings);
	}

	PackTextures(PackFiles files, PackProperties properties, Map<String, String> consts, List<String> warnings) {
		GpuDevice device = RenderSystem.getDevice();
		CommandEncoder encoder = device.createCommandEncoder();
		this.white = this.solid(encoder, "white", new Vector4f(1, 1, 1, 1));
		this.black = this.solid(encoder, "black", new Vector4f(0, 0, 0, 0));
		this.flatNormals = this.solid(encoder, "flat normals", new Vector4f(0.5f, 0.5f, 1, 1));
		GpuTexture shadow = device.createTexture("Afterburner no shadow", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT
			| GpuTexture.USAGE_COPY_DST, GpuFormat.D32_FLOAT, 1, 1, 1, 1);
		encoder.clearDepthTexture(shadow, 1.0);
		this.noShadow = new Bound(this.keep(shadow), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		int maxUnits = GL11C.glGetInteger(GL20C.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS);
		this.firstRawUnit = maxUnits >= FIRST_RAW_UNIT + RAW_UNITS ? FIRST_RAW_UNIT : PackComputes.FIRST_UNIT;
		this.rawUnitCount = Math.max(0, Math.min(RAW_UNITS, maxUnits - this.firstRawUnit));

		Bound noise = null;
		for (PackProperties.Entry e : properties.withPrefix("texture.")) {
			String[] parts = e.key().split("\\.", 3);
			String value = e.value().strip();
			String[] words = value.split("\\s+");
			boolean isRaw = words.length > 1 && words[1].toUpperCase(Locale.ROOT).startsWith("TEXTURE_");
			if (parts.length == 2 && parts[1].equals("noise")) {
				if (isRaw) warnings.add(e.key() + ": the noise texture can't be raw data");
				else noise = this.load(files, value, warnings);
				continue;
			}
			if (parts.length != 3) continue;
			String name = parts[2].replaceFirst("\\.\\d+$", "");
			String sampler = GlslTranslator.samplerGlslName(GlslTranslator.canonicalSampler(name, TranslateTarget.Kind.FULLSCREEN, false));
			if (isRaw) {
				this.raw(parts[1], sampler, files, words, value, warnings);
				continue;
			}
			Bound t = this.load(files, value, warnings);
			if (t != null) this.custom.computeIfAbsent(parts[1], k -> new HashMap<>()).put(sampler, t);
		}
		if (CUSTOM_TEXTURES) {
			for (PackProperties.Entry e : properties.withPrefix("customTexture.")) this.customTexture(files, e, warnings);
		}
		this.noise = noise != null ? noise : this.randomNoise(encoder, CUSTOM_TEXTURES ? noiseResolution(consts) : 256);
	}

	static int noiseResolution(Map<String, String> consts) {
		String value = consts.get("noiseTextureResolution");
		if (value == null) return 256;
		try {
			return Math.max(1, Math.min(4096, (int) Math.round(Double.parseDouble(value.strip().replaceAll("[fF]$", "")))));
		} catch (NumberFormatException e) {
			return 256;
		}
	}

	private void customTexture(PackFiles files, PackProperties.Entry e, List<String> warnings) {
		String name = e.key().substring("customTexture.".length());
		String value = e.value().strip();
		if (name.isEmpty() || value.isEmpty()) return;
		if (value.indexOf(' ') >= 0) {
			warnings.add(e.key() + ": raw textures aren't supported (" + value + ")");
			return;
		}
		String sampler = GlslTranslator.samplerGlslName(GlslTranslator.canonicalSampler(name, TranslateTarget.Kind.FULLSCREEN, false));
		if (value.indexOf(':') >= 0) {
			if (value.equals(LIGHTMAP) || value.equals(LIGHTMAP_OLD)) {
				this.live.put(sampler, new Live(null));
				return;
			}
			String[] parts = value.split(":", 2);
			Identifier id = Identifier.tryBuild(parts[0], parts[1]);
			if (id == null) {
				warnings.add(e.key() + ": " + value + " isn't a resource location");
				return;
			}
			this.live.put(sampler, new Live(id));
			return;
		}
		Bound t = this.load(files, value, warnings);
		if (t != null) this.global.put(sampler, t);
	}

	private static @Nullable Bound resolve(Live live) {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (live.id() == null) {
				GpuTextureView lightmap = mc.gameRenderer.lightmap();
				return lightmap == null ? null : new Bound(lightmap, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			}
			AbstractTexture texture = mc.getTextureManager().getTexture(live.id());
			GpuTextureView view = texture.getTextureView();
			return view == null ? null : new Bound(view, texture.getSampler());
		} catch (RuntimeException e) {
			return null;
		}
	}

	@Nullable Bound custom(String stage, String sampler) {
		Map<String, Bound> forStage = this.custom.get(stage);
		Bound own = forStage == null ? null : forStage.get(sampler);
		if (own != null || (this.global.isEmpty() && this.live.isEmpty())) return own;
		return this.custom(stage).get(sampler);
	}

	Map<String, Bound> custom(String stage) {
		Map<String, Bound> own = this.custom.getOrDefault(stage, Map.of());
		if (this.global.isEmpty() && this.live.isEmpty()) return own;
		Cached cached = this.merged.get(stage);
		int n = this.live.size();
		GpuTextureView[] views = new GpuTextureView[n];
		Bound[] bounds = new Bound[n];
		boolean same = cached != null;
		int i = 0;
		for (Live l : this.live.values()) {
			Bound b = resolve(l);
			bounds[i] = b;
			views[i] = b == null ? null : b.view();
			same &= cached != null && cached.views()[i] == views[i];
			i++;
		}
		if (same) return cached.map();
		Map<String, Bound> map = new HashMap<>(this.global);
		i = 0;
		for (String sampler : this.live.keySet()) {
			if (bounds[i] != null) map.put(sampler, bounds[i]);
			i++;
		}
		map.putAll(own);
		this.merged.put(stage, new Cached(views, map));
		return map;
	}

	Set<String> rawSamplers() {
		return Set.copyOf(this.rawUnits.keySet());
	}

	Map<String, ExternalBindings.Slot> slots() {
		Map<String, ExternalBindings.Slot> out = new LinkedHashMap<>();
		int binding = 0;
		for (Map.Entry<String, RawUnit> e : this.rawUnits.entrySet()) {
			out.put(e.getKey(), new ExternalBindings.Slot(ExternalBindings.Kind.SAMPLER, binding++, e.getValue().unit()));
		}
		return out;
	}

	void bindRaw(String stage, @Nullable String under) {
		if (this.rawUnits.isEmpty()) return;
		String key = under == null ? stage : stage + " " + under;
		if (key.equals(this.rawBound)) return;
		this.rawBound = key;
		Map<String, Raw> own = this.raw.getOrDefault(stage, Map.of());
		Map<String, Raw> fallback = under == null ? Map.of() : this.raw.getOrDefault(under, Map.of());
		for (Map.Entry<String, RawUnit> e : this.rawUnits.entrySet()) {
			Raw t = own.get(e.getKey());
			if (t == null) t = fallback.get(e.getKey());
			RawUnit unit = e.getValue();
			GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit.unit());
			GL11C.glBindTexture(unit.target(), t == null ? 0 : t.id());
			GL33C.glBindSampler(unit.unit(), 0);
		}
		GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
	}

	void newFrame() {
		this.rawBound = null;
	}

	private Bound solid(CommandEncoder encoder, String name, Vector4f color) {
		GpuTexture t = RenderSystem.getDevice().createTexture("Afterburner " + name, GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT
			| GpuTexture.USAGE_COPY_DST, GpuFormat.RGBA8_UNORM, 1, 1, 1, 1);
		encoder.clearColorTexture(t, color);
		return new Bound(this.keep(t), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
	}

	private Bound randomNoise(CommandEncoder encoder, int size) {
		Random random = new Random(0);
		try (NativeImage image = new NativeImage(size, size, false)) {
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) image.setPixel(x, y, 0xFF000000 | random.nextInt(0x1000000));
			}
			return new Bound(this.upload(encoder, "noise", image), RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
		}
	}

	private @Nullable Bound load(PackFiles files, String path, List<String> warnings) {
		try {
			byte[] bytes = read(files, path);
			if (bytes == null) {
				warnings.add("Texture " + path + " not found");
				return null;
			}
			Meta meta = meta(files, path);
			try (NativeImage image = NativeImage.read(bytes)) {
				GpuTextureView view = this.upload(RenderSystem.getDevice().createCommandEncoder(), path, image);
				FilterMode filter = meta.blur() ? FilterMode.LINEAR : FilterMode.NEAREST;
				GpuSampler sampler = meta.clamp() ? RenderSystem.getSamplerCache().getClampToEdge(filter) : RenderSystem.getSamplerCache().getRepeat(filter);
				return new Bound(view, sampler);
			}
		} catch (Exception e) {
			warnings.add("Texture " + path + ": " + e);
			return null;
		}
	}

	private static byte @Nullable [] read(PackFiles files, String path) throws IOException {
		if (GAME_TEXTURE.matcher(path).matches()) {
			String[] parts = path.split(":", 2);
			Identifier id = Identifier.tryBuild(parts[0], parts[1]);
			Optional<Resource> resource = id == null ? Optional.empty() : Minecraft.getInstance().getResourceManager().getResource(id);
			if (resource.isEmpty()) return null;
			try (InputStream in = resource.get().open()) {
				return in.readAllBytes();
			}
		}
		return files.readBytes("/" + path.replace('\\', '/').replaceAll("^/+", ""));
	}

	private static Meta meta(PackFiles files, String path) throws IOException {
		byte[] bytes = read(files, path + ".mcmeta");
		if (bytes == null) return new Meta(false, false);
		JsonElement json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
		if (json.isJsonObject() && json.getAsJsonObject().get("texture") instanceof JsonObject texture) {
			return new Meta(texture.has("blur") && texture.get("blur").getAsBoolean(), texture.has("clamp") && texture.get("clamp").getAsBoolean());
		}
		return new Meta(false, false);
	}

	private void raw(String stage, String sampler, PackFiles files, String[] words, String value, List<String> warnings) {
		String type = words[1].toUpperCase(Locale.ROOT);
		int target;
		int sides;
		switch (type) {
			case "TEXTURE_1D" -> {
				target = GL11C.GL_TEXTURE_1D;
				sides = 1;
			}
			case "TEXTURE_3D" -> {
				target = GL12C.GL_TEXTURE_3D;
				sides = 3;
			}
			case "TEXTURE_RECTANGLE" -> {
				target = GL31C.GL_TEXTURE_RECTANGLE;
				sides = 2;
			}
			case "TEXTURE_2D" -> {
				warnings.add("Texture " + value + ": raw 2D textures aren't supported");
				return;
			}
			default -> {
				warnings.add("Texture " + value + ": unknown type " + words[1] + " (TEXTURE_1D, TEXTURE_2D, TEXTURE_3D or TEXTURE_RECTANGLE)");
				return;
			}
		}
		String name = GlslTranslator.rawSamplerName(sampler, type);
		if (name == null) return;
		if (words.length != 5 + sides) {
			warnings.add("Texture " + value + ": a " + type + " needs an internal format, " + sides + " sizes, a pixel format and a pixel type");
			return;
		}
		int internal = PackStorage.internalFormat(words[2]);
		int format = pixelFormat(words[3 + sides]);
		int pixelType = pixelType(words[4 + sides]);
		int[] size = {1, 1, 1};
		try {
			for (int i = 0; i < sides; i++) size[i] = Integer.parseInt(words[3 + i]);
		} catch (NumberFormatException e) {
			size[0] = 0;
		}
		if (internal == 0 || format == 0 || pixelType == 0 || size[0] <= 0 || size[1] <= 0 || size[2] <= 0) {
			warnings.add("Texture " + value + ": can't read its layout");
			return;
		}
		RawUnit unit = this.rawUnits.get(name);
		if (unit != null && unit.target() != target) {
			warnings.add("Texture " + value + ": " + name + " is a texture of another type in another stage");
			return;
		}
		if (unit == null && this.rawUnits.size() >= this.rawUnitCount) {
			warnings.add("Texture " + value + ": no texture unit left for it (" + this.rawUnitCount + " for raw textures)");
			return;
		}
		byte[] bytes;
		Meta meta;
		try {
			bytes = read(files, words[0]);
			meta = bytes == null ? null : meta(files, words[0]);
		} catch (Exception e) {
			warnings.add("Texture " + value + ": " + e);
			return;
		}
		if (bytes == null) {
			warnings.add("Texture " + words[0] + " not found");
			return;
		}
		long needed = (long) size[0] * size[1] * size[2] * pixelBytes(format, pixelType);
		if (bytes.length < needed) {
			warnings.add("Texture " + value + ": " + bytes.length + " bytes, its layout needs " + needed);
			return;
		}
		boolean integer = words[3 + sides].toUpperCase(Locale.ROOT).endsWith("_INTEGER");
		int id = this.upload(target, internal, size, format, pixelType, bytes, meta.blur() && !integer, !meta.clamp());
		this.rawTextures.add(id);
		if (unit == null) this.rawUnits.put(name, new RawUnit(this.firstRawUnit + this.rawUnits.size(), target));
		this.raw.computeIfAbsent(stage, k -> new HashMap<>()).put(name, new Raw(target, id));
	}

	private int upload(int target, int internal, int[] size, int format, int type, byte[] bytes, boolean linear, boolean repeat) {
		ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
		try {
			data.put(bytes).flip();
			int id = GL11C.glGenTextures();
			GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + this.firstRawUnit);
			GL11C.glBindTexture(target, id);
			int filter = linear ? GL11C.GL_LINEAR : GL11C.GL_NEAREST;
			int wrap = repeat && target != GL31C.GL_TEXTURE_RECTANGLE ? GL11C.GL_REPEAT : GL12C.GL_CLAMP_TO_EDGE;
			GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MIN_FILTER, filter);
			GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MAG_FILTER, filter);
			GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_WRAP_S, wrap);
			GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_WRAP_T, wrap);
			GL11C.glTexParameteri(target, GL12C.GL_TEXTURE_WRAP_R, wrap);
			if (target != GL31C.GL_TEXTURE_RECTANGLE) GL11C.glTexParameteri(target, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
			GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
			GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 1);
			GlStateManager._pixelStore(GL11C.GL_UNPACK_ROW_LENGTH, 0);
			GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_ROWS, 0);
			GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
			GlStateManager._pixelStore(GL12C.GL_UNPACK_IMAGE_HEIGHT, 0);
			GlStateManager._pixelStore(GL12C.GL_UNPACK_SKIP_IMAGES, 0);
			switch (target) {
				case GL11C.GL_TEXTURE_1D -> GL11C.glTexImage1D(target, 0, internal, size[0], 0, format, type, data);
				case GL12C.GL_TEXTURE_3D -> GL12C.glTexImage3D(target, 0, internal, size[0], size[1], size[2], 0, format, type, data);
				default -> GL11C.glTexImage2D(target, 0, internal, size[0], size[1], 0, format, type, data);
			}
			GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 4);
			GL11C.glBindTexture(target, 0);
			GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
			this.rawBound = null;
			return id;
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private static int pixelFormat(String name) {
		return switch (name.toUpperCase(Locale.ROOT)) {
			case "RED" -> GL11C.GL_RED;
			case "RG" -> GL30C.GL_RG;
			case "RGB" -> GL11C.GL_RGB;
			case "BGR" -> GL12C.GL_BGR;
			case "RGBA" -> GL11C.GL_RGBA;
			case "BGRA" -> GL12C.GL_BGRA;
			case "RED_INTEGER" -> GL30C.GL_RED_INTEGER;
			case "RG_INTEGER" -> GL30C.GL_RG_INTEGER;
			case "RGB_INTEGER" -> GL30C.GL_RGB_INTEGER;
			case "BGR_INTEGER" -> GL30C.GL_BGR_INTEGER;
			case "RGBA_INTEGER" -> GL30C.GL_RGBA_INTEGER;
			case "BGRA_INTEGER" -> GL30C.GL_BGRA_INTEGER;
			default -> 0;
		};
	}

	private static int pixelType(String name) {
		return switch (name.toUpperCase(Locale.ROOT)) {
			case "BYTE" -> GL11C.GL_BYTE;
			case "SHORT" -> GL11C.GL_SHORT;
			case "INT" -> GL11C.GL_INT;
			case "HALF_FLOAT" -> GL30C.GL_HALF_FLOAT;
			case "FLOAT" -> GL11C.GL_FLOAT;
			case "UNSIGNED_BYTE" -> GL11C.GL_UNSIGNED_BYTE;
			case "UNSIGNED_BYTE_3_3_2" -> GL12C.GL_UNSIGNED_BYTE_3_3_2;
			case "UNSIGNED_BYTE_2_3_3_REV" -> GL12C.GL_UNSIGNED_BYTE_2_3_3_REV;
			case "UNSIGNED_SHORT" -> GL11C.GL_UNSIGNED_SHORT;
			case "UNSIGNED_SHORT_5_6_5" -> GL12C.GL_UNSIGNED_SHORT_5_6_5;
			case "UNSIGNED_SHORT_5_6_5_REV" -> GL12C.GL_UNSIGNED_SHORT_5_6_5_REV;
			case "UNSIGNED_SHORT_4_4_4_4" -> GL12C.GL_UNSIGNED_SHORT_4_4_4_4;
			case "UNSIGNED_SHORT_4_4_4_4_REV" -> GL12C.GL_UNSIGNED_SHORT_4_4_4_4_REV;
			case "UNSIGNED_SHORT_5_5_5_1" -> GL12C.GL_UNSIGNED_SHORT_5_5_5_1;
			case "UNSIGNED_SHORT_1_5_5_5_REV" -> GL12C.GL_UNSIGNED_SHORT_1_5_5_5_REV;
			case "UNSIGNED_INT" -> GL11C.GL_UNSIGNED_INT;
			case "UNSIGNED_INT_8_8_8_8" -> GL12C.GL_UNSIGNED_INT_8_8_8_8;
			case "UNSIGNED_INT_8_8_8_8_REV" -> GL12C.GL_UNSIGNED_INT_8_8_8_8_REV;
			case "UNSIGNED_INT_10_10_10_2" -> GL12C.GL_UNSIGNED_INT_10_10_10_2;
			case "UNSIGNED_INT_2_10_10_10_REV" -> GL12C.GL_UNSIGNED_INT_2_10_10_10_REV;
			default -> 0;
		};
	}

	private static int pixelBytes(int format, int type) {
		int channels = switch (format) {
			case GL11C.GL_RED, GL30C.GL_RED_INTEGER -> 1;
			case GL30C.GL_RG, GL30C.GL_RG_INTEGER -> 2;
			case GL11C.GL_RGB, GL12C.GL_BGR, GL30C.GL_RGB_INTEGER, GL30C.GL_BGR_INTEGER -> 3;
			default -> 4;
		};
		return switch (type) {
			case GL11C.GL_BYTE, GL11C.GL_UNSIGNED_BYTE -> channels;
			case GL11C.GL_SHORT, GL11C.GL_UNSIGNED_SHORT, GL30C.GL_HALF_FLOAT -> 2 * channels;
			case GL11C.GL_INT, GL11C.GL_UNSIGNED_INT, GL11C.GL_FLOAT -> 4 * channels;
			case GL12C.GL_UNSIGNED_BYTE_3_3_2, GL12C.GL_UNSIGNED_BYTE_2_3_3_REV -> 1;
			case GL12C.GL_UNSIGNED_SHORT_5_6_5, GL12C.GL_UNSIGNED_SHORT_5_6_5_REV, GL12C.GL_UNSIGNED_SHORT_4_4_4_4,
				GL12C.GL_UNSIGNED_SHORT_4_4_4_4_REV, GL12C.GL_UNSIGNED_SHORT_5_5_5_1, GL12C.GL_UNSIGNED_SHORT_1_5_5_5_REV -> 2;
			default -> 4;
		};
	}

	private GpuTextureView upload(CommandEncoder encoder, String name, NativeImage image) {
		GpuFormat format = switch (image.format().components()) {
			case 1 -> GpuFormat.R8_UNORM;
			case 2 -> GpuFormat.RG8_UNORM;
			case 3 -> GpuFormat.RGB8_UNORM;
			default -> GpuFormat.RGBA8_UNORM;
		};
		GpuTexture t = RenderSystem.getDevice().createTexture("Afterburner " + name, GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, format,
			image.getWidth(), image.getHeight(), 1, 1);
		encoder.writeToTexture(t, image);
		return this.keep(t);
	}

	private GpuTextureView keep(GpuTexture t) {
		GpuTextureView view = RenderSystem.getDevice().createTextureView(t);
		this.textures.add(t);
		this.views.add(view);
		return view;
	}

	@Override
	public void close() {
		for (GpuTextureView v : this.views) v.close();
		for (GpuTexture t : this.textures) t.close();
		this.views.clear();
		this.textures.clear();
		this.merged.clear();
		for (int id : this.rawTextures) GL11C.glDeleteTextures(id);
		this.rawTextures.clear();
		if (!this.rawUnits.isEmpty()) ExternalBindings.clear();
	}
}
