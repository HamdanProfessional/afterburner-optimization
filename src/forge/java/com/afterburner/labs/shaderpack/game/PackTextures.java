package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.GlslTranslator;
import com.afterburner.labs.shaderpack.PackFiles;
import com.afterburner.labs.shaderpack.PackProperties;
import com.afterburner.labs.shaderpack.TranslateTarget;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.system.MemoryUtil;

final class PackTextures implements AutoCloseable {
	record Bound(int target, int texture) {}

	private final List<Integer> textures = new ArrayList<>();
	private final Map<String, Map<String, Integer>> custom = new HashMap<>();
	private final Map<String, Map<String, List<Bound>>> others = new HashMap<>();
	final int white;
	final int black;
	final int noShadow;
	final int noise;
	final int flatNormals;

	PackTextures(PackFiles files, PackProperties properties, List<String> warnings) {
		this.white = this.solid(0xFFFFFFFF);
		this.black = this.solid(0x00000000);
		this.flatNormals = this.solid(0xFFFF8080);
		this.noShadow = this.keep(Gl.texture(Gl.Format.DEPTH, 1, 1, true, false));
		Gl.clearDepth(this.noShadow, 1.0F);

		int noise = 0;
		for (PackProperties.Entry e : properties.withPrefix("texture.")) {
			String[] parts = e.key().split("\\.", 3);
			if (parts.length == 2 && parts[1].equals("noise")) {
				Bound t = this.load(files, e.value(), warnings);
				if (t != null && t.target() == GL11C.GL_TEXTURE_2D) noise = t.texture();
				else if (t != null) warnings.add("texture.noise: not a 2D texture");
				continue;
			}
			if (parts.length != 3) continue;
			Bound t = this.load(files, e.value(), warnings);
			if (t == null) continue;
			String name = parts[2].replaceFirst("\\.\\d$", "");
			String sampler = GlslTranslator.samplerGlslName(GlslTranslator.canonicalSampler(name, TranslateTarget.Kind.FULLSCREEN, false));
			if (t.target() == GL11C.GL_TEXTURE_2D) this.custom.computeIfAbsent(parts[1], k -> new HashMap<>()).put(sampler, t.texture());
			else this.others.computeIfAbsent(parts[1], k -> new HashMap<>()).computeIfAbsent(sampler, k -> new ArrayList<>()).add(t);
		}
		this.noise = noise != 0 ? noise : this.randomNoise();
	}

	Map<String, List<Bound>> others(String stage) {
		return this.others.getOrDefault(stage, Map.of());
	}

	int custom(String stage, String sampler) {
		Map<String, Integer> forStage = this.custom.get(stage);
		Integer t = forStage == null ? null : forStage.get(sampler);
		return t == null ? 0 : t;
	}

	Map<String, Integer> custom(String stage) {
		return this.custom.getOrDefault(stage, Map.of());
	}

	private int solid(int rgba) {
		IntBuffer pixel = MemoryUtil.memAllocInt(1);
		try {
			pixel.put(0, rgba);
			return this.keep(Gl.texture(1, 1, pixel, false, false));
		} finally {
			MemoryUtil.memFree(pixel);
		}
	}

	private int randomNoise() {
		Random random = new Random(0);
		IntBuffer pixels = MemoryUtil.memAllocInt(256 * 256);
		try {
			for (int i = 0; i < 256 * 256; i++) {
				int rgb = random.nextInt(0x1000000);
				pixels.put(i, 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 0xFF));
			}
			return this.keep(Gl.texture(256, 256, pixels, true, true));
		} finally {
			MemoryUtil.memFree(pixels);
		}
	}

	private @Nullable Bound load(PackFiles files, String value, List<String> warnings) {
		String[] words = value.strip().split("\\s+");
		String path = words[0];
		try {
			boolean game = path.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
			byte[] bytes = game ? gameBytes(path) : files.readBytes(file(path));
			if (bytes == null) {
				warnings.add("Texture " + path + " not found");
				return null;
			}
			byte[] meta = game ? gameBytes(path + ".mcmeta") : files.readBytes(file(path) + ".mcmeta");
			boolean blur = false;
			boolean clamp = false;
			if (meta != null) {
				JsonElement json = JsonParser.parseString(new String(meta, StandardCharsets.UTF_8));
				if (json.isJsonObject() && json.getAsJsonObject().get("texture") instanceof JsonObject texture) {
					blur = texture.has("blur") && texture.get("blur").getAsBoolean();
					clamp = texture.has("clamp") && texture.get("clamp").getAsBoolean();
				}
			}
			if (words.length > 1) return this.raw(words, bytes, blur, clamp, value, warnings);
			try (NativeImage image = NativeImage.read(NativeImage.Format.RGBA, new ByteArrayInputStream(bytes))) {
				int w = image.getWidth(), h = image.getHeight();
				IntBuffer pixels = MemoryUtil.memAllocInt(w * h);
				try {
					for (int y = 0; y < h; y++) {
						for (int x = 0; x < w; x++) pixels.put(y * w + x, image.getPixelRGBA(x, y));
					}
					return new Bound(GL11C.GL_TEXTURE_2D, this.keep(Gl.texture(w, h, pixels, blur, !clamp)));
				} finally {
					MemoryUtil.memFree(pixels);
				}
			}
		} catch (Exception e) {
			warnings.add("Texture " + path + ": " + e);
			return null;
		}
	}

	private static String file(String path) {
		return "/" + path.replace('\\', '/').replaceAll("^/+", "");
	}

	private static byte @Nullable [] gameBytes(String location) throws IOException {
		ResourceLocation id = ResourceLocation.tryParse(location);
		if (id == null || Minecraft.getInstance().getResourceManager().getResource(id).isEmpty()) return null;
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
			return in.readAllBytes();
		}
	}

	private @Nullable Bound raw(String[] words, byte[] bytes, boolean blur, boolean clamp, String value, List<String> warnings) {
		int target;
		int sides;
		switch (words[1].toUpperCase(Locale.ROOT)) {
			case "TEXTURE_1D" -> {
				target = GL11C.GL_TEXTURE_1D;
				sides = 1;
			}
			case "TEXTURE_2D" -> {
				target = GL11C.GL_TEXTURE_2D;
				sides = 2;
			}
			case "TEXTURE_3D" -> {
				target = GL12C.GL_TEXTURE_3D;
				sides = 3;
			}
			case "TEXTURE_RECTANGLE" -> {
				target = GL31C.GL_TEXTURE_RECTANGLE;
				sides = 2;
			}
			default -> {
				warnings.add("Texture " + value + ": unknown type " + words[1] + " (TEXTURE_1D, TEXTURE_2D, TEXTURE_3D or TEXTURE_RECTANGLE)");
				return null;
			}
		}
		if (words.length != 5 + sides) {
			warnings.add("Texture " + value + ": a " + words[1] + " needs an internal format, " + sides + " sizes, a pixel format and a pixel type");
			return null;
		}
		int internal = PackStorage.internalFormat(words[2]);
		int format = pixelFormat(words[3 + sides]);
		int type = pixelType(words[4 + sides]);
		int[] size = {1, 1, 1};
		try {
			for (int i = 0; i < sides; i++) size[i] = Integer.parseInt(words[3 + i]);
		} catch (NumberFormatException e) {
			size[0] = 0;
		}
		if (internal == 0 || format == 0 || type == 0 || size[0] <= 0 || size[1] <= 0 || size[2] <= 0) {
			warnings.add("Texture " + value + ": can't read its layout");
			return null;
		}
		long needed = (long) size[0] * size[1] * size[2] * pixelBytes(format, type);
		if (bytes.length < needed) {
			warnings.add("Texture " + value + ": " + bytes.length + " bytes, its layout needs " + needed);
			return null;
		}
		boolean integer = words[3 + sides].toUpperCase(Locale.ROOT).endsWith("_INTEGER");
		ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
		try {
			data.put(bytes).flip();
			return new Bound(target, this.keep(Gl.rawTexture(target, internal, size, format, type, data, blur && !integer, !clamp)));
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

	private int keep(int texture) {
		this.textures.add(texture);
		return texture;
	}

	@Override
	public void close() {
		for (int t : this.textures) Gl.deleteTexture(t);
		this.textures.clear();
	}
}
