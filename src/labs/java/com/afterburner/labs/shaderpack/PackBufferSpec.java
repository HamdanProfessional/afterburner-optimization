package com.afterburner.labs.shaderpack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class PackBufferSpec {
	public static final boolean MIPMAPS = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.mipmaps", "true").strip());
	public static final boolean BUFFER_SIZES = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.bufferSizes", "true").strip());
	public static final int BUFFERS = 16;
	public static final String[] LEGACY = {"gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4"};
	private static final int MAX_SIDE = 16384;

	private PackBufferSpec() {
	}

	public record Format(String name, int internal, int external, int type, int components, boolean integer, String gpu, int stored) {
		public boolean exact() {
			return this.internal == this.stored;
		}
	}

	private static final int RED = 0x1903, RG = 0x8227, RGB = 0x1907, RGBA = 0x1908;
	private static final int RED_INTEGER = 0x8D94, RG_INTEGER = 0x8228, RGB_INTEGER = 0x8D98, RGBA_INTEGER = 0x8D99;
	private static final int UBYTE = 0x1401, BYTE = 0x1400, USHORT = 0x1403, SHORT = 0x1402, UINT = 0x1405, INT = 0x1404, HALF = 0x140B, FLOAT = 0x1406;
	private static final int UINT_2_10_10_10_REV = 0x8368, UINT_10F_11F_11F_REV = 0x8C3B, UINT_5_9_9_9_REV = 0x8C3E;
	private static final int UBYTE_3_3_2 = 0x8032, USHORT_5_6_5 = 0x8363, USHORT_5_5_5_1 = 0x8034, USHORT_4_4_4_4 = 0x8033;

	private static final Map<String, Integer> GPU = new LinkedHashMap<>();
	private static final Map<String, Format> FORMATS = new LinkedHashMap<>();

	private static void gpu(String name, int internal) {
		GPU.put(name, internal);
	}

	private static void format(String name, int internal, int components, boolean integer, int type, String gpu) {
		int external = switch (components) {
			case 1 -> integer ? RED_INTEGER : RED;
			case 2 -> integer ? RG_INTEGER : RG;
			case 3 -> integer ? RGB_INTEGER : RGB;
			default -> integer ? RGBA_INTEGER : RGBA;
		};
		Integer stored = GPU.get(gpu);
		if (stored == null) throw new IllegalStateException(gpu);
		FORMATS.put(name, new Format(name, internal, external, type, components, integer, gpu, stored));
	}

	static {
		gpu("R8_UNORM", 33321); gpu("RG8_UNORM", 33323); gpu("RGBA8_UNORM", 32856);
		gpu("R8_SNORM", 36756); gpu("RG8_SNORM", 36757); gpu("RGBA8_SNORM", 36759);
		gpu("R16_UNORM", 33322); gpu("RG16_UNORM", 33324); gpu("RGBA16_UNORM", 32859);
		gpu("R16_SNORM", 36760); gpu("RG16_SNORM", 36761); gpu("RGBA16_SNORM", 36763);
		gpu("R16_FLOAT", 33325); gpu("RG16_FLOAT", 33327); gpu("RGBA16_FLOAT", 34842);
		gpu("R32_FLOAT", 33326); gpu("RG32_FLOAT", 33328); gpu("RGBA32_FLOAT", 34836);
		gpu("R8_SINT", 33329); gpu("R8_UINT", 33330); gpu("R16_SINT", 33331); gpu("R16_UINT", 33332);
		gpu("R32_SINT", 33333); gpu("R32_UINT", 33334);
		gpu("RG8_SINT", 33335); gpu("RG8_UINT", 33336); gpu("RG16_SINT", 33337); gpu("RG16_UINT", 33338);
		gpu("RG32_SINT", 33339); gpu("RG32_UINT", 33340);
		gpu("RGBA8_SINT", 36238); gpu("RGBA8_UINT", 36220); gpu("RGBA16_SINT", 36232); gpu("RGBA16_UINT", 36214);
		gpu("RGBA32_SINT", 36226); gpu("RGBA32_UINT", 36208);
		gpu("RGB10A2_UNORM", 32857); gpu("RGB10A2_UINT", 36975); gpu("RG11B10_FLOAT", 35898);

		format("R8", 33321, 1, false, UBYTE, "R8_UNORM");
		format("RG8", 33323, 2, false, UBYTE, "RG8_UNORM");
		format("RGB8", 32849, 3, false, UBYTE, "RGBA8_UNORM");
		format("RGBA8", 32856, 4, false, UBYTE, "RGBA8_UNORM");
		format("R8_SNORM", 36756, 1, false, BYTE, "R8_SNORM");
		format("RG8_SNORM", 36757, 2, false, BYTE, "RG8_SNORM");
		format("RGB8_SNORM", 36758, 3, false, BYTE, "RGBA8_SNORM");
		format("RGBA8_SNORM", 36759, 4, false, BYTE, "RGBA8_SNORM");
		format("R16", 33322, 1, false, USHORT, "R16_UNORM");
		format("RG16", 33324, 2, false, USHORT, "RG16_UNORM");
		format("RGB16", 32852, 3, false, USHORT, "RGBA16_UNORM");
		format("RGBA16", 32859, 4, false, USHORT, "RGBA16_UNORM");
		format("R16_SNORM", 36760, 1, false, SHORT, "R16_SNORM");
		format("RG16_SNORM", 36761, 2, false, SHORT, "RG16_SNORM");
		format("RGB16_SNORM", 36762, 3, false, SHORT, "RGBA16_SNORM");
		format("RGBA16_SNORM", 36763, 4, false, SHORT, "RGBA16_SNORM");
		format("R16F", 33325, 1, false, HALF, "R16_FLOAT");
		format("RG16F", 33327, 2, false, HALF, "RG16_FLOAT");
		format("RGB16F", 34843, 3, false, HALF, "RGBA16_FLOAT");
		format("RGBA16F", 34842, 4, false, HALF, "RGBA16_FLOAT");
		format("R32F", 33326, 1, false, FLOAT, "R32_FLOAT");
		format("RG32F", 33328, 2, false, FLOAT, "RG32_FLOAT");
		format("RGB32F", 34837, 3, false, FLOAT, "RGBA32_FLOAT");
		format("RGBA32F", 34836, 4, false, FLOAT, "RGBA32_FLOAT");
		format("R8I", 33329, 1, true, BYTE, "R8_SINT");
		format("RG8I", 33335, 2, true, BYTE, "RG8_SINT");
		format("RGB8I", 36239, 3, true, BYTE, "RGBA8_SINT");
		format("RGBA8I", 36238, 4, true, BYTE, "RGBA8_SINT");
		format("R8UI", 33330, 1, true, UBYTE, "R8_UINT");
		format("RG8UI", 33336, 2, true, UBYTE, "RG8_UINT");
		format("RGB8UI", 36221, 3, true, UBYTE, "RGBA8_UINT");
		format("RGBA8UI", 36220, 4, true, UBYTE, "RGBA8_UINT");
		format("R16I", 33331, 1, true, SHORT, "R16_SINT");
		format("RG16I", 33337, 2, true, SHORT, "RG16_SINT");
		format("RGB16I", 36233, 3, true, SHORT, "RGBA16_SINT");
		format("RGBA16I", 36232, 4, true, SHORT, "RGBA16_SINT");
		format("R16UI", 33332, 1, true, USHORT, "R16_UINT");
		format("RG16UI", 33338, 2, true, USHORT, "RG16_UINT");
		format("RGB16UI", 36215, 3, true, USHORT, "RGBA16_UINT");
		format("RGBA16UI", 36214, 4, true, USHORT, "RGBA16_UINT");
		format("R32I", 33333, 1, true, INT, "R32_SINT");
		format("RG32I", 33339, 2, true, INT, "RG32_SINT");
		format("RGB32I", 36227, 3, true, INT, "RGBA32_SINT");
		format("RGBA32I", 36226, 4, true, INT, "RGBA32_SINT");
		format("R32UI", 33334, 1, true, UINT, "R32_UINT");
		format("RG32UI", 33340, 2, true, UINT, "RG32_UINT");
		format("RGB32UI", 36209, 3, true, UINT, "RGBA32_UINT");
		format("RGBA32UI", 36208, 4, true, UINT, "RGBA32_UINT");
		format("RGB10_A2", 32857, 4, false, UINT_2_10_10_10_REV, "RGB10A2_UNORM");
		format("RGB10_A2UI", 36975, 4, true, UINT_2_10_10_10_REV, "RGB10A2_UINT");
		format("R11F_G11F_B10F", 35898, 3, false, UINT_10F_11F_11F_REV, "RG11B10_FLOAT");
		format("RGB9_E5", 35901, 3, false, UINT_5_9_9_9_REV, "RG11B10_FLOAT");
		format("R3_G3_B2", 10768, 3, false, UBYTE_3_3_2, "RGBA8_UNORM");
		format("RGB4", 32847, 3, false, UBYTE, "RGBA8_UNORM");
		format("RGB5", 32848, 3, false, UBYTE, "RGBA8_UNORM");
		format("RGB565", 36194, 3, false, USHORT_5_6_5, "RGBA8_UNORM");
		format("RGBA2", 32853, 4, false, UBYTE, "RGBA8_UNORM");
		format("RGBA4", 32854, 4, false, USHORT_4_4_4_4, "RGBA8_UNORM");
		format("RGB5_A1", 32855, 4, false, USHORT_5_5_5_1, "RGBA8_UNORM");
		format("SRGB8", 35905, 3, false, UBYTE, "RGBA8_UNORM");
		format("SRGB8_ALPHA8", 35907, 4, false, UBYTE, "RGBA8_UNORM");
		format("RGB10", 32850, 3, false, USHORT, "RGBA16_UNORM");
		format("RGB12", 32851, 3, false, USHORT, "RGBA16_UNORM");
		format("RGBA12", 32858, 4, false, USHORT, "RGBA16_UNORM");
	}

	public static @Nullable Format format(String name) {
		return FORMATS.get(name.strip().toUpperCase(Locale.ROOT));
	}

	public static Map<String, Format> formats() {
		return java.util.Collections.unmodifiableMap(FORMATS);
	}

	public static Map<String, Integer> gpuFormats() {
		return java.util.Collections.unmodifiableMap(GPU);
	}

	public record Side(boolean relative, float value) {
		public int resolve(int render) {
			return this.relative ? Math.max(1, (int) (render * this.value)) : Math.max(1, (int) this.value);
		}
	}

	public record Size(Side x, Side y) {
		public int width(int renderWidth) {
			return this.x.resolve(renderWidth);
		}

		public int height(int renderHeight) {
			return this.y.resolve(renderHeight);
		}
	}

	public static @Nullable Size parseSize(String text) {
		String[] parts = text.strip().split("\\s+");
		if (parts.length < 1 || parts.length > 2) return null;
		Side x = side(parts[0]);
		Side y = parts.length == 2 ? side(parts[1]) : x;
		return x == null || y == null ? null : new Size(x, y);
	}

	private static @Nullable Side side(String token) {
		float v;
		try {
			v = Float.parseFloat(token.strip().replaceAll("[fF]$", ""));
		} catch (NumberFormatException e) {
			return null;
		}
		if (!(v > 0) || Float.isInfinite(v)) return null;
		boolean fraction = v <= 1.0F || token.contains(".") || token.contains("e") || token.contains("E");
		if (!fraction && v > MAX_SIDE) return null;
		return new Side(fraction, v);
	}

	public static final class Settings {
		private final PackProperties properties;
		private final String folder;
		private final Map<String, GlslPreprocessor.Macro> options = new LinkedHashMap<>();

		public Settings(PackLoader.Loaded pack) {
			this.properties = pack.properties;
			this.folder = pack.folder;
			for (PackLoader.Program p : pack.programs.values()) {
				this.options.putAll(p.vsh().macros);
				this.options.putAll(p.fsh().macros);
			}
		}

		private @Nullable String value(String key) {
			String value = this.properties.get(key);
			return value == null ? null : PackImages.expand(value, this.options);
		}

		public @Nullable Size size(int buffer, List<String> warnings) {
			if (!BUFFER_SIZES) return null;
			String key = "size.buffer.colortex" + buffer;
			String value = this.value(key);
			if (value == null && buffer < LEGACY.length) {
				key = "size.buffer." + LEGACY[buffer];
				value = this.value(key);
			}
			if (value == null) return null;
			Size size = parseSize(value);
			if (size == null) {
				warnings.add(key + " = " + value + ": not a size (two numbers: fractions of the screen like 0.5, or pixels)");
				return null;
			}
			return size;
		}

		public Viewport viewport(String pass, List<String> warnings) {
			if (!BUFFER_SIZES) return Viewport.FULL;
			String key = this.folder.isEmpty() ? null : "scale." + this.folder + "/" + pass;
			String value = key == null ? null : this.value(key);
			if (value == null) {
				key = "scale." + pass;
				value = this.value(key);
			}
			if (value == null) return Viewport.FULL;
			Viewport v = parseViewport(value);
			if (v == null) {
				warnings.add(key + " = " + value + ": not a scale (a number above 0 up to 1, then optionally two offsets from 0 to below 1)");
				return Viewport.FULL;
			}
			return v;
		}

		public Map<Integer, Boolean> flips(String pass, List<String> warnings) {
			Map<Integer, Boolean> out = new HashMap<>();
			this.flips("flip." + pass + ".", out, warnings);
			if (!this.folder.isEmpty()) this.flips("flip." + this.folder + "/" + pass + ".", out, warnings);
			return out;
		}

		private void flips(String prefix, Map<Integer, Boolean> out, List<String> warnings) {
			for (PackProperties.Entry e : this.properties.withPrefix(prefix)) {
				String name = e.key().substring(prefix.length());
				int b = buffer(name);
				String value = PackImages.expand(e.value(), this.options).strip().toLowerCase(Locale.ROOT);
				if (b < 0 || !(value.equals("true") || value.equals("false"))) {
					warnings.add(e.key() + " = " + e.value() + ": not a buffer flip (flip.PASS.colortexN = true or false)");
					continue;
				}
				out.put(b, value.equals("true"));
			}
		}
	}

	public static int buffer(String name) {
		String n = name.strip();
		if (n.startsWith("colortex")) {
			try {
				int b = Integer.parseInt(n.substring("colortex".length()));
				return b >= 0 && b < 16 ? b : -1;
			} catch (NumberFormatException e) {
				return -1;
			}
		}
		for (int b = 0; b < LEGACY.length; b++) if (LEGACY[b].equals(n)) return b;
		return -1;
	}

	public record Viewport(float scale, float offsetX, float offsetY) {
		public static final Viewport FULL = new Viewport(1, 0, 0);

		public int[] area(int width, int height) {
			int w = Math.max(1, (int) (width * this.scale));
			int h = Math.max(1, (int) (height * this.scale));
			int x = Math.max(0, (int) (width * this.offsetX));
			int y = Math.max(0, (int) (height * this.offsetY));
			w = Math.min(w, Math.max(1, width - x));
			h = Math.min(h, Math.max(1, height - y));
			x = Math.min(x, width - w);
			y = Math.min(y, height - h);
			return new int[] {x, y, w, h};
		}
	}

	public static @Nullable Viewport parseViewport(String text) {
		String[] parts = text.strip().split("\\s+");
		if (parts.length != 1 && parts.length != 3) return null;
		float[] v = new float[3];
		try {
			for (int i = 0; i < parts.length; i++) v[i] = Float.parseFloat(parts[i].replaceAll("[fF]$", ""));
		} catch (NumberFormatException e) {
			return null;
		}
		if (!(v[0] > 0) || v[0] > 1 || v[1] < 0 || v[1] >= 1 || v[2] < 0 || v[2] >= 1) return null;
		return new Viewport(v[0], v[1], v[2]);
	}

	public static int mipLevels(int width, int height) {
		return 32 - Integer.numberOfLeadingZeros(Math.max(1, Math.min(width, height)));
	}

	public static int mipmapMask(Map<String, String> consts) {
		if (!MIPMAPS) return 0;
		int mask = 0;
		for (int b = 0; b < BUFFERS; b++) {
			if (flagged(consts, "colortex" + b) || b < LEGACY.length && flagged(consts, LEGACY[b])) mask |= 1 << b;
		}
		return mask;
	}

	private static boolean flagged(Map<String, String> consts, String name) {
		String value = consts.get(name + "MipmapEnabled");
		return value != null && value.strip().equalsIgnoreCase("true");
	}

	public static boolean canMip(@Nullable Format format) {
		return format == null || !format.integer();
	}
}
