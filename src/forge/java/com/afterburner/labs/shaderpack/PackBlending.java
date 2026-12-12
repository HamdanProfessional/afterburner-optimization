package com.afterburner.labs.shaderpack;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class PackBlending {
	private static final List<String> OLD_NAMES = List.of("gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4");
	private static final Set<String> FACTORS = Set.of("ZERO", "ONE", "SRC_COLOR", "ONE_MINUS_SRC_COLOR", "DST_COLOR", "ONE_MINUS_DST_COLOR",
		"SRC_ALPHA", "ONE_MINUS_SRC_ALPHA", "DST_ALPHA", "ONE_MINUS_DST_ALPHA", "SRC_ALPHA_SATURATE");
	private static final Optional<Factors> SPIDER_EYES = Optional.of(new Factors("SRC_ALPHA", "ONE", "ZERO", "ONE"));

	public record Factors(String srcColor, String dstColor, String srcAlpha, String dstAlpha) {
	}

	private final Map<String, Optional<Factors>> programs = new HashMap<>();
	private final Map<String, Map<Integer, Optional<Factors>>> buffers = new HashMap<>();

	private PackBlending() {
	}

	static PackBlending parse(PackProperties properties, List<String> warnings) {
		PackBlending out = new PackBlending();
		for (PackProperties.Entry e : properties.withPrefix("blend.")) {
			String rest = e.key().substring("blend.".length());
			int dot = rest.indexOf('.');
			String program = dot < 0 ? rest : rest.substring(0, dot);
			Optional<Factors> blend = function(e.value());
			if (program.isEmpty() || blend == null) {
				warnings.add(e.origin() + ": can't read " + e.key() + "=" + e.value());
				continue;
			}
			if (dot < 0) {
				out.programs.put(program, blend);
				continue;
			}
			int buffer = buffer(rest.substring(dot + 1));
			if (buffer < 0) {
				warnings.add(e.origin() + ": " + e.key() + " names no buffer we know");
				continue;
			}
			out.buffers.computeIfAbsent(program, p -> new HashMap<>()).put(buffer, blend);
		}
		return out;
	}

	private static @Nullable Optional<Factors> function(String value) {
		String v = value.strip();
		if (v.equalsIgnoreCase("off")) return Optional.empty();
		String[] parts = v.toUpperCase(Locale.ROOT).split("\\s+");
		if (parts.length != 4) return null;
		for (String p : parts) if (!FACTORS.contains(p)) return null;
		return Optional.of(new Factors(parts[0], parts[1], parts[2], parts[3]));
	}

	private static int buffer(String name) {
		int old = OLD_NAMES.indexOf(name);
		if (old >= 0) return old;
		if (!name.startsWith("colortex")) return -1;
		try {
			int b = Integer.parseInt(name.substring("colortex".length()));
			return b >= 0 && b < 16 ? b : -1;
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	public @Nullable Optional<Factors> blend(String slot, String program, int buffer) {
		Map<Integer, Optional<Factors>> own = this.buffers.get(program);
		if (own != null && buffer >= 0) {
			Optional<Factors> b = own.get(buffer);
			if (b != null) return b;
		}
		Optional<Factors> all = this.programs.get(program);
		if (all != null) return all;
		if (slot.equals("shadow") || slot.startsWith("shadow_")) return Optional.empty();
		if (slot.equals("gbuffers_spidereyes")) return SPIDER_EYES;
		return null;
	}

	public int count() {
		int n = this.programs.size();
		for (Map<Integer, Optional<Factors>> m : this.buffers.values()) n += m.size();
		return n;
	}
}
