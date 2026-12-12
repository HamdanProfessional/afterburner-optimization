package com.afterburner.labs.shaderpack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class PackBufferSpec {
	public static final boolean BUFFER_SIZES = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.bufferSizes", "true").strip());
	public static final int BUFFERS = 16;
	public static final String[] LEGACY = {"gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4"};
	private static final int MAX_SIDE = 16384;

	private PackBufferSpec() {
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

	public static int buffer(String name) {
		String n = name.strip();
		if (n.startsWith("colortex")) {
			try {
				int b = Integer.parseInt(n.substring("colortex".length()));
				return b >= 0 && b < BUFFERS ? b : -1;
			} catch (NumberFormatException e) {
				return -1;
			}
		}
		for (int b = 0; b < LEGACY.length; b++) if (LEGACY[b].equals(n)) return b;
		return -1;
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
}
