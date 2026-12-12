package com.afterburner.labs.shaderpack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class PackPrograms {
	public record Source(String name, String vertex, String fragment) {}

	private static final Map<String, @Nullable String> FALLBACKS = new LinkedHashMap<>();
	public static final boolean DH_SHADOW = Boolean.getBoolean("afterburner.labs.dhShadow");

	static {
		fallback("gbuffers_basic", null);
		fallback("gbuffers_line", "gbuffers_basic");
		fallback("gbuffers_textured", "gbuffers_basic");
		fallback("gbuffers_textured_lit", "gbuffers_textured");
		fallback("gbuffers_skybasic", "gbuffers_basic");
		fallback("gbuffers_skytextured", "gbuffers_textured");
		fallback("gbuffers_clouds", "gbuffers_textured");
		fallback("gbuffers_terrain", "gbuffers_textured_lit");
		fallback("gbuffers_terrain_solid", "gbuffers_terrain");
		fallback("gbuffers_terrain_cutout", "gbuffers_terrain");
		fallback("gbuffers_damagedblock", "gbuffers_terrain");
		fallback("gbuffers_block", "gbuffers_terrain");
		fallback("gbuffers_block_translucent", "gbuffers_block");
		fallback("gbuffers_beaconbeam", "gbuffers_textured");
		fallback("gbuffers_item", "gbuffers_textured_lit");
		fallback("gbuffers_entities", "gbuffers_textured_lit");
		fallback("gbuffers_entities_translucent", "gbuffers_entities");
		fallback("gbuffers_entities_glowing", "gbuffers_entities");
		fallback("gbuffers_lightning", "gbuffers_entities");
		fallback("gbuffers_armor_glint", "gbuffers_textured");
		fallback("gbuffers_spidereyes", "gbuffers_textured");
		fallback("gbuffers_hand", "gbuffers_textured_lit");
		fallback("gbuffers_weather", "gbuffers_textured_lit");
		fallback("gbuffers_particles", "gbuffers_textured_lit");
		fallback("gbuffers_particles_translucent", "gbuffers_particles");
		fallback("gbuffers_water", "gbuffers_terrain");
		fallback("gbuffers_hand_water", "gbuffers_hand");
		fallback("shadow", null);
		fallback("shadow_solid", "shadow");
		fallback("shadow_cutout", "shadow");
		fallback("shadow_water", "shadow");
		fallback("shadow_entities", "shadow");
		fallback("shadow_lightning", "shadow_entities");
		fallback("shadow_block", "shadow");
		fallback("final", null);
		fallback("dh_terrain", null);
		fallback("dh_water", null);
		if (DH_SHADOW) fallback("dh_shadow", null);
	}

	private static void fallback(String name, @Nullable String to) {
		FALLBACKS.put(name, to);
	}

	public static final List<String> PASS_GROUPS = List.of("shadowcomp", "prepare", "deferred", "composite");
	public static final List<String> COMPUTE_GROUPS = List.of("setup", "begin", "shadowcomp", "prepare", "deferred", "composite");

	private final String folder;
	private final Map<String, Source> found = new LinkedHashMap<>();
	private final Map<String, List<String>> computes = new LinkedHashMap<>();

	private PackPrograms(String folder) {
		this.folder = folder;
	}

	public static PackPrograms load(PackFiles pack, String folder, Predicate<String> enabled) throws IOException {
		PackPrograms set = new PackPrograms(folder);
		List<String> names = new ArrayList<>(FALLBACKS.keySet());
		for (String group : PASS_GROUPS) {
			names.add(group);
			for (int i = 1; i < 100; i++) names.add(group + i);
		}
		for (String name : names) {
			Source source = set.find(pack, name);
			if (source == null) continue;
			String worldKey = folder.isEmpty() ? null : "program." + folder + "/" + name + ".enabled";
			if (worldKey != null && !enabled.test(worldKey)) continue;
			if (!enabled.test("program." + name + ".enabled")) continue;
			set.found.put(name, source);
		}

		Set<String> csh = new HashSet<>();
		for (String path : pack.list()) if (path.endsWith(".csh")) csh.add(path);
		if (csh.isEmpty()) return set;
		for (String group : COMPUTE_GROUPS) {
			for (int i = 0; i < 100; i++) {
				String name = i == 0 ? group : group + i;
				List<String> files = set.findComputes(csh, name);
				if (files.isEmpty()) continue;
				String worldKey = folder.isEmpty() ? null : "program." + folder + "/" + name + ".enabled";
				if (worldKey != null && !enabled.test(worldKey)) continue;
				if (!enabled.test("program." + name + ".enabled")) continue;
				files.removeIf(path -> !set.fileEnabled(path, enabled));
				if (!files.isEmpty()) set.computes.put(name, files);
			}
		}
		return set;
	}

	private boolean fileEnabled(String path, Predicate<String> enabled) {
		String base = path.substring(path.lastIndexOf('/') + 1, path.length() - ".csh".length());
		if (!this.folder.isEmpty() && !enabled.test("program." + this.folder + "/" + base + ".enabled")) return false;
		return enabled.test("program." + base + ".enabled");
	}

	private List<String> findComputes(Set<String> csh, String name) {
		List<String> out = new ArrayList<>();
		for (String dir : this.folder.isEmpty() ? new String[] {"/"} : new String[] {"/" + this.folder + "/", "/"}) {
			if (csh.contains(dir + name + ".csh")) out.add(dir + name + ".csh");
			for (char c = 'a'; c <= 'z'; c++) {
				String path = dir + name + "_" + c + ".csh";
				if (csh.contains(path)) out.add(path);
			}
			if (!out.isEmpty()) return out;
		}
		return out;
	}

	public Map<String, List<String>> computes() {
		return this.computes;
	}

	private @Nullable Source find(PackFiles pack, String name) throws IOException {
		for (String dir : this.folder.isEmpty() ? new String[] {"/"} : new String[] {"/" + this.folder + "/", "/"}) {
			String vsh = dir + name + ".vsh";
			String fsh = dir + name + ".fsh";
			if (pack.exists(vsh) && pack.exists(fsh)) return new Source(name, vsh, fsh);
		}
		return null;
	}

	public @Nullable Source get(String name) {
		String current = name;
		while (current != null) {
			Source source = this.found.get(current);
			if (source != null) return source;
			current = FALLBACKS.get(current);
		}
		return null;
	}

	public List<Source> passes(String group) {
		List<Source> out = new ArrayList<>();
		Source first = this.found.get(group);
		if (first != null) out.add(first);
		for (int i = 1; i < 100; i++) {
			Source s = this.found.get(group + i);
			if (s != null) out.add(s);
		}
		return out;
	}

	public Map<String, Source> all() {
		return this.found;
	}

	public static String dimensionFolder(PackFiles pack, @Nullable PackProperties dimensions, String dimensionId) throws IOException {
		if (dimensions != null) {
			for (PackProperties.Entry e : dimensions.withPrefix("dimension.")) {
				for (String id : e.value().split("[\\s,]+")) {
					if (id.equals(dimensionId) || (id.equals("*") && !dimensionId.isEmpty())) return e.key().substring("dimension.".length());
				}
			}
		}
		String folder = switch (dimensionId) {
			case "minecraft:overworld" -> "world0";
			case "minecraft:the_nether" -> "world-1";
			case "minecraft:the_end" -> "world1";
			default -> "";
		};
		if (folder.isEmpty()) return "";
		for (String name : FALLBACKS.keySet()) if (pack.exists("/" + folder + "/" + name + ".fsh")) return folder;
		for (String group : PASS_GROUPS) if (pack.exists("/" + folder + "/" + group + ".fsh")) return folder;
		return "";
	}
}
