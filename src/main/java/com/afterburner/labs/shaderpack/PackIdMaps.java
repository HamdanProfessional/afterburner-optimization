package com.afterburner.labs.shaderpack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PackIdMaps {
	public static final PackIdMaps NONE = new PackIdMaps(Map.of(), Map.of(), List.of());
	public static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.itemIds"));

	public final Map<String, Integer> items;
	public final Map<String, Integer> entities;
	public final List<String> warnings;

	PackIdMaps(Map<String, Integer> items, Map<String, Integer> entities, List<String> warnings) {
		this.items = items;
		this.entities = entities;
		this.warnings = warnings;
	}

	public static PackIdMaps read(PackFiles pack, Map<String, String> macros) {
		return read(pack, macros, Map.of());
	}

	public static PackIdMaps read(PackFiles pack, Map<String, String> macros, Map<String, GlslPreprocessor.Macro> options) {
		if (!ENABLED) return NONE;
		List<String> warnings = new ArrayList<>();
		Map<String, Integer> items = file(pack, "/item.properties", "item.", macros, options, warnings);
		Map<String, Integer> entities = file(pack, "/entity.properties", "entity.", macros, options, warnings);
		if (items.isEmpty() && entities.isEmpty() && warnings.isEmpty()) return NONE;
		return new PackIdMaps(Map.copyOf(items), Map.copyOf(entities), List.copyOf(warnings));
	}

	private static Map<String, Integer> file(PackFiles pack, String path, String prefix, Map<String, String> macros,
			Map<String, GlslPreprocessor.Macro> options, List<String> warnings) {
		Map<String, Integer> out = new LinkedHashMap<>();
		if (!pack.exists(path)) return out;
		try {
			GlslPreprocessor pp = new GlslPreprocessor(pack::read, GlslPreprocessor.Mode.PROPERTIES);
			pp.defineAll(options);
			PackMacros.apply(pp, macros);
			parse(PackProperties.parse(pp.process(path)), prefix, path.substring(1), out, warnings);
		} catch (GlslPreprocessor.PreprocessException e) {
			warnings.add(path.substring(1) + ": " + e.getMessage());
		}
		return out;
	}

	public static void parse(PackProperties properties, String prefix, String file, Map<String, Integer> out, List<String> warnings) {
		for (PackProperties.Entry e : properties.withPrefix(prefix)) {
			int id;
			try {
				id = Integer.parseInt(e.key().substring(prefix.length()).strip());
			} catch (NumberFormatException ex) {
				warnings.add(file + ": " + e.key() + " isn't a number");
				continue;
			}
			for (String part : e.value().split("\\s+")) {
				if (part.isEmpty()) continue;
				if (part.contains("=")) {
					warnings.add(file + ": " + e.key() + ": state properties aren't supported: " + part);
					continue;
				}
				out.put(normalize(part), id);
			}
		}
	}

	public static String tagName(String namespace, String path) {
		boolean tag = false;
		if (!namespace.isEmpty() && (namespace.charAt(0) == '#' || namespace.charAt(0) == '%')) {
			tag = true;
			namespace = namespace.substring(1);
		}
		if (!path.isEmpty() && (path.charAt(0) == '#' || path.charAt(0) == '%')) {
			tag = true;
			path = path.substring(1);
		}
		if (!tag || path.isEmpty()) return null;
		return (namespace.isEmpty() ? "minecraft" : namespace) + ":" + path;
	}

	public static String normalize(String id) {
		return id.indexOf(':') >= 0 ? id : "minecraft:" + id;
	}

	public int item(String id) {
		return this.items.getOrDefault(normalize(id), -1);
	}

	public int entity(String id) {
		return this.entities.getOrDefault(normalize(id), IdPalette.ENABLED ? -1 : 0);
	}

	public int blockEntity(String id) {
		return this.entities.getOrDefault(normalize(id), IdPalette.ENABLED ? -1 : 0);
	}
}
