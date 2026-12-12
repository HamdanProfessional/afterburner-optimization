package com.afterburner.labs.shaderpack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PackMacros {
	public static final int MC_VERSION = 260300;
	public static final int GL_VERSION = 330;
	public static final int IRIS_VERSION = 11103;

	public static final String[] RENDER_STAGES = {
		"NONE", "SKY", "SUNSET", "CUSTOM_SKY", "SUN", "MOON", "STARS", "VOID", "TERRAIN_SOLID", "TERRAIN_CUTOUT_MIPPED",
		"TERRAIN_CUTOUT", "ENTITIES", "BLOCK_ENTITIES", "DESTROY", "OUTLINE", "DEBUG", "HAND_SOLID", "TERRAIN_TRANSLUCENT",
		"TRIPWIRE", "PARTICLES", "CLOUDS", "RAIN_SNOW", "WORLD_BORDER", "HAND_TRANSLUCENT"
	};

	private static final String[] EXTENSIONS = {
		"GL_ARB_shader_texture_lod", "GL_EXT_gpu_shader4", "GL_ARB_explicit_attrib_location", "GL_ARB_separate_shader_objects"
	};

	private PackMacros() {
	}

	public static Map<String, String> of(String vendor, String renderer, int mipmapLevel) {
		Map<String, String> m = new LinkedHashMap<>();
		m.put("MC_VERSION", Integer.toString(MC_VERSION));
		m.put("MC_GL_VERSION", Integer.toString(GL_VERSION));
		m.put("MC_GLSL_VERSION", Integer.toString(GL_VERSION));

		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		m.put(os.contains("win") ? "MC_OS_WINDOWS" : os.contains("mac") ? "MC_OS_MAC" : os.contains("linux") ? "MC_OS_LINUX"
			: IRIS_MACROS ? "MC_OS_UNKNOWN" : "MC_OS_OTHER", "");

		String v = vendor.toLowerCase(Locale.ROOT);
		String vendorMacro = v.startsWith("ati") ? "MC_GL_VENDOR_ATI"
			: v.contains("amd") ? "MC_GL_VENDOR_AMD"
			: v.contains("intel") ? "MC_GL_VENDOR_INTEL"
			: v.contains("nvidia") ? "MC_GL_VENDOR_NVIDIA"
			: v.contains("mesa") ? "MC_GL_VENDOR_MESA"
			: v.contains("x.org") ? "MC_GL_VENDOR_XORG"
			: "MC_GL_VENDOR_OTHER";
		m.put(vendorMacro, "");

		String r = renderer.toLowerCase(Locale.ROOT);
		String rendererMacro = r.contains("amd") || r.contains("ati") || r.contains("radeon") ? "MC_GL_RENDERER_RADEON"
			: r.contains("quadro") ? "MC_GL_RENDERER_QUADRO"
			: r.contains("geforce") || r.contains("nvidia") ? "MC_GL_RENDERER_GEFORCE"
			: r.contains("intel") ? "MC_GL_RENDERER_INTEL"
			: r.contains("gallium") ? "MC_GL_RENDERER_GALLIUM"
			: r.contains("mesa") ? "MC_GL_RENDERER_MESA"
			: IRIS_MACROS && r.startsWith("apple") ? "MC_GL_RENDERER_APPLE"
			: "MC_GL_RENDERER_OTHER";
		m.put(rendererMacro, "");

		for (String extension : EXTENSIONS) m.put("MC_" + extension, "");

		m.put("MC_NORMAL_MAP", "");
		m.put("MC_SPECULAR_MAP", "");
		m.put("MC_RENDER_QUALITY", "1.0");
		m.put("MC_SHADOW_QUALITY", "1.0");
		m.put("MC_HAND_DEPTH", "0.125");
		m.put("MC_MIPMAP_LEVEL", Integer.toString(mipmapLevel));

		for (int i = 0; i < RENDER_STAGES.length; i++) m.put("MC_RENDER_STAGE_" + RENDER_STAGES[i], Integer.toString(i));
		return m;
	}

	public static final boolean IRIS_MACROS = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.irisMacros"));
	public static final int MAX_COLOR_BUFFERS = 16;

	public static void addIris(Map<String, String> m, boolean compute) {
		if (!IRIS_MACROS) {
			if (compute) addIris(m);
			return;
		}
		m.put("IS_IRIS", "");
		m.put("IRIS_VERSION", Integer.toString(IRIS_VERSION));
		m.put("MAX_COLOR_BUFFERS", Integer.toString(MAX_COLOR_BUFFERS));
		m.put("IRIS_TAG_SUPPORT", "2");
		m.put("IRIS_HAS_TRANSLUCENCY_SORTING", "");
		if (IdPalette.ENABLED) m.put("IRIS_REQUIRES_SEPARATE_ENTITY_DRAWS", "");
		for (PackFeatures.Flag flag : PackFeatures.Flag.values()) if (flag.supported(compute)) m.put(flag.macro(), "");
	}

	public static void addIris(Map<String, String> m) {
		m.put("IS_IRIS", "");
		m.put("IRIS_VERSION", Integer.toString(IRIS_VERSION));
		m.put("IRIS_FEATURE_CUSTOM_IMAGES", "");
		m.put("IRIS_FEATURE_SSBO", "");
		m.put("IRIS_FEATURE_COMPUTE_SHADERS", "");
		m.put("IRIS_FEATURE_REVERSED_CULLING", "");
		m.put("IRIS_HAS_TRANSLUCENCY_SORTING", "");
	}

	public static final String[] FAR_MATERIALS = {
		"UNKNOWN", "LEAVES", "STONE", "WOOD", "METAL", "DIRT", "LAVA", "DEEPSLATE", "SNOW", "SAND", "TERRACOTTA", "NETHER_STONE", "WATER", "GRASS",
		"AIR", "ILLUMINATED"
	};

	public static void addFarTerrain(Map<String, String> m) {
		m.put("DISTANT_HORIZONS", "");
		for (int i = 0; i < FAR_MATERIALS.length; i++) m.put("DH_BLOCK_" + FAR_MATERIALS[i], Integer.toString(i));
	}

	public static final String[] BIOME_CATEGORIES = {
		"NONE", "TAIGA", "EXTREME_HILLS", "JUNGLE", "MESA", "PLAINS", "SAVANNA", "ICY", "THE_END", "BEACH", "FOREST", "OCEAN", "DESERT",
		"RIVER", "SWAMP", "MUSHROOM", "NETHER", "MOUNTAIN", "UNDERGROUND"
	};

	public static Map<String, String> addBiomes(Map<String, String> m, List<String> biomes) {
		for (int i = 0; i < biomes.size(); i++) m.put("BIOME_" + biomes.get(i).toUpperCase(Locale.ROOT), Integer.toString(i));
		for (int i = 0; i < BIOME_CATEGORIES.length; i++) m.put("CAT_" + BIOME_CATEGORIES[i], Integer.toString(i));
		m.put("PPT_NONE", "0");
		m.put("PPT_RAIN", "1");
		m.put("PPT_SNOW", "2");
		return m;
	}

	public static void apply(GlslPreprocessor preprocessor, Map<String, String> macros) {
		macros.forEach(preprocessor::define);
	}
}
