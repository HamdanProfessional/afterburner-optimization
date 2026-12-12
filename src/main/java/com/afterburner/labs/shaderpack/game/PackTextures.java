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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

final class PackTextures implements AutoCloseable {
	record Bound(GpuTextureView view, GpuSampler sampler) {}

	static final boolean CUSTOM_TEXTURES = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.customTextures"));
	static final String LIGHTMAP = "minecraft:dynamic/lightmap_1";
	private static final String LIGHTMAP_OLD = "minecraft:dynamic/light_map_1";

	private record Live(@Nullable Identifier id) {}

	private record Cached(GpuTextureView[] views, Map<String, Bound> map) {}

	private final List<GpuTexture> textures = new ArrayList<>();
	private final List<GpuTextureView> views = new ArrayList<>();
	private final Map<String, Map<String, Bound>> custom = new HashMap<>();
	private final Map<String, Bound> global = new HashMap<>();
	private final Map<String, Live> live = new HashMap<>();
	private final Map<String, Cached> merged = new HashMap<>();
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

		Bound noise = null;
		for (PackProperties.Entry e : properties.withPrefix("texture.")) {
			String[] parts = e.key().split("\\.", 3);
			if (parts.length == 2 && parts[1].equals("noise")) {
				noise = this.load(files, e.value(), warnings);
				continue;
			}
			if (parts.length != 3) continue;
			Bound t = this.load(files, e.value(), warnings);
			if (t == null) continue;
			String sampler = GlslTranslator.samplerGlslName(GlslTranslator.canonicalSampler(parts[2], TranslateTarget.Kind.FULLSCREEN, false));
			this.custom.computeIfAbsent(parts[1], k -> new HashMap<>()).put(sampler, t);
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
		String file = "/" + path.strip().replace('\\', '/').replaceAll("^/+", "");
		try {
			byte[] bytes = files.readBytes(file);
			if (bytes == null) {
				warnings.add("Texture " + path + " not found");
				return null;
			}
			boolean blur = false;
			boolean clamp = false;
			byte[] meta = files.readBytes(file + ".mcmeta");
			if (meta != null) {
				JsonElement json = JsonParser.parseString(new String(meta, StandardCharsets.UTF_8));
				if (json.isJsonObject() && json.getAsJsonObject().get("texture") instanceof JsonObject texture) {
					blur = texture.has("blur") && texture.get("blur").getAsBoolean();
					clamp = texture.has("clamp") && texture.get("clamp").getAsBoolean();
				}
			}
			try (NativeImage image = NativeImage.read(bytes)) {
				GpuTextureView view = this.upload(RenderSystem.getDevice().createCommandEncoder(), path, image);
				FilterMode filter = blur ? FilterMode.LINEAR : FilterMode.NEAREST;
				GpuSampler sampler = clamp ? RenderSystem.getSamplerCache().getClampToEdge(filter) : RenderSystem.getSamplerCache().getRepeat(filter);
				return new Bound(view, sampler);
			}
		} catch (Exception e) {
			warnings.add("Texture " + path + ": " + e);
			return null;
		}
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
	}
}
