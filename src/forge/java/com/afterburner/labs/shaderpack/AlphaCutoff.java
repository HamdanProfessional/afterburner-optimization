package com.afterburner.labs.shaderpack;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public record AlphaCutoff(String function, float reference) {
	public static final AlphaCutoff OFF = new AlphaCutoff("ALWAYS", 0.0F);
	public static final AlphaCutoff ONE_TENTH = new AlphaCutoff("GREATER", 0.1F);
	public static final AlphaCutoff NON_ZERO = new AlphaCutoff("GREATER", 0.0001F);
	private static final Map<String, String> OPERATORS = Map.of("LESS", "<", "EQUAL", "==", "LEQUAL", "<=", "GREATER", ">", "NOTEQUAL", "!=",
		"GEQUAL", ">=");

	public @Nullable String keeps(String alpha) {
		if (this.function.equals("ALWAYS")) return null;
		if (this.function.equals("NEVER")) return "false";
		return alpha + " " + OPERATORS.get(this.function) + " " + this.glslReference();
	}

	public String glslReference() {
		return new BigDecimal(Float.toString(this.reference)).toPlainString();
	}

	public static @Nullable AlphaCutoff parse(String value) {
		String[] parts = value.strip().split("\\s+");
		if (parts.length == 1 && (parts[0].equalsIgnoreCase("off") || parts[0].equalsIgnoreCase("false"))) return OFF;
		if (parts.length != 2) return null;
		String function = parts[0].toUpperCase(Locale.ROOT);
		if (function.startsWith("GL_")) function = function.substring("GL_".length());
		if (!function.equals("NEVER") && !function.equals("ALWAYS") && !OPERATORS.containsKey(function)) return null;
		try {
			float reference = Float.parseFloat(parts[1]);
			return Float.isFinite(reference) ? new AlphaCutoff(function, reference) : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	static Map<String, AlphaCutoff> directives(PackProperties properties, List<String> warnings) {
		Map<String, AlphaCutoff> out = new HashMap<>();
		for (PackProperties.Entry e : properties.withPrefix("alphaTest.")) {
			String program = e.key().substring("alphaTest.".length());
			AlphaCutoff test = parse(e.value());
			if (program.isEmpty() || test == null) {
				warnings.add(e.origin() + ": can't read " + e.key() + "=" + e.value());
				continue;
			}
			out.put(program, test);
		}
		return out;
	}
}
