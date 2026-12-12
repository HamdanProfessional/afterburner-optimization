package com.afterburner.labs.shaderpack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class PackFeatures {
	static final boolean ENTITY_TRANSLUCENT_ON = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.entityTranslucent"));
	static final boolean BLOCK_EMISSION_ON = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.blockEmission"));

	public enum Flag {
		SEPARATE_HARDWARE_SAMPLERS,
		HIGHER_SHADOWCOLOR,
		CUSTOM_IMAGES,
		PER_BUFFER_BLENDING,
		COMPUTE_SHADERS,
		TESSELLATION_SHADERS,
		ENTITY_TRANSLUCENT,
		REVERSED_CULLING,
		BLOCK_EMISSION_ATTRIBUTE,
		CAN_DISABLE_WEATHER,
		SSBO,
		FADE_VARIABLE,
		TEXTURE_FILTERING;

		public boolean supported(boolean compute) {
			return switch (this) {
				case SEPARATE_HARDWARE_SAMPLERS, REVERSED_CULLING -> true;
				case CUSTOM_IMAGES, COMPUTE_SHADERS, SSBO -> compute;
				case FADE_VARIABLE -> TranslateTarget.FADE;
				case ENTITY_TRANSLUCENT -> ENTITY_TRANSLUCENT_ON;
				case BLOCK_EMISSION_ATTRIBUTE -> BLOCK_EMISSION_ON;
				default -> false;
			};
		}

		public String macro() {
			return "IRIS_FEATURE_" + this.name();
		}
	}

	private PackFeatures() {
	}

	public static Flag parse(String name) {
		String n = name.strip().toUpperCase(Locale.ROOT);
		if (n.equals("TESSELATION_SHADERS")) n = "TESSELLATION_SHADERS";
		try {
			return Flag.valueOf(n);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public record Declared(List<String> required, List<String> optional) {
		public static final Declared NONE = new Declared(List.of(), List.of());

		public List<String> missing(boolean compute) {
			List<String> out = new ArrayList<>();
			for (String name : this.required) {
				Flag flag = parse(name);
				if (flag == null || !flag.supported(compute)) out.add(name);
			}
			return out;
		}

		public Set<Flag> usable(boolean compute) {
			Set<Flag> out = new LinkedHashSet<>();
			for (List<String> list : List.of(this.optional, this.required)) {
				for (String name : list) {
					Flag flag = parse(name);
					if (flag != null && flag.supported(compute)) out.add(flag);
				}
			}
			return out;
		}
	}

	public static Declared declared(PackProperties properties) {
		return new Declared(split(properties.get("iris.features.required")), split(properties.get("iris.features.optional")));
	}

	private static List<String> split(String value) {
		List<String> out = new ArrayList<>();
		if (value != null) for (String part : value.strip().split("\\s+")) if (!part.isEmpty()) out.add(part);
		return out;
	}

	public static Set<Flag> available(Map<String, String> macros) {
		Set<Flag> out = new LinkedHashSet<>();
		for (Flag flag : Flag.values()) if (macros.containsKey(flag.macro())) out.add(flag);
		return out;
	}

	public static boolean compute(Map<String, String> macros) {
		return macros.containsKey(Flag.COMPUTE_SHADERS.macro());
	}

	public static Map<String, String> shaderMacros(Map<String, String> macros, Declared declared) {
		Map<String, String> out = new LinkedHashMap<>(macros);
		boolean compute = compute(macros);
		for (Flag flag : Flag.values()) out.remove(flag.macro());
		for (Flag flag : declared.usable(compute)) out.put(flag.macro(), "");
		return out;
	}

	public static final class MissingFeatureException extends IOException {
		public MissingFeatureException(String message) {
			super(message);
		}
	}

	public static String refusal(List<String> missing, boolean compute) {
		StringBuilder b = new StringBuilder("This shader pack needs ");
		for (int i = 0; i < missing.size(); i++) {
			if (i > 0) b.append(", ");
			b.append(missing.get(i));
		}
		b.append(" (iris.features.required), which ").append(compute ? "Afterburner's shader pack loader doesn't have yet."
			: "needs OpenGL 4.3 (compute shaders, images and storage buffers) or isn't in Afterburner's shader pack loader yet.");
		return b.toString();
	}
}
