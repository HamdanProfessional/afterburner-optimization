package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.PackLoader;
import com.afterburner.labs.shaderpack.PackProperties;
import java.util.Map;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public final class PackToggles {
	private PackToggles() {
	}

	public enum Clouds {
		DEFAULT, OFF, FAST, FANCY
	}

	public enum Particles {
		UNSET, BEFORE, MIXED, AFTER
	}

	public record Values(boolean shadowEnabled, boolean shadowEntities, boolean shadowBlockEntities, boolean shadowPlayer, boolean sun, boolean moon,
			boolean stars, boolean vignette, boolean underwaterOverlay, boolean rainDepth, boolean beaconBeamDepth, Clouds clouds,
			boolean separateAo, boolean directionalShading, Particles particles) {
		public boolean castsOthers() {
			return this.shadowEntities || this.shadowBlockEntities || this.shadowPlayer;
		}
	}

	public static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.packToggles"));

	public static final boolean SEPARATE_AO = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.separateAo"));
	public static final boolean OLD_LIGHTING = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.oldLighting"));

	public static final Values NONE = new Values(true, true, true, true, true, true, true, true, true, false, false, Clouds.DEFAULT, false, true, Particles.UNSET);

	public static final Values LEGACY = new Values(true, true, true, true, true, true, true, true, true, false, false, Clouds.DEFAULT, false, true, Particles.UNSET);

	private static PackLoader.@Nullable Loaded cachedFor;
	private static Values cached = NONE;

	public static Values of(PackLoader.@Nullable Loaded pack) {
		if (pack == null) return NONE;
		if (!ENABLED) return LEGACY;
		if (pack == cachedFor) return cached;
		Values v = read(pack.properties, pack.consts);
		cached = v;
		cachedFor = pack;
		return v;
	}

	public static Values read(PackProperties properties, Map<String, String> consts) {
		return new Values(
			bool(properties, consts, "shadow.enabled", true),
			bool(properties, consts, "shadowEntities", true),
			bool(properties, consts, "shadowBlockEntities", true),
			bool(properties, consts, "shadowPlayer", false),
			bool(properties, consts, "sun", true),
			bool(properties, consts, "moon", true),
			bool(properties, consts, "stars", true),
			bool(properties, consts, "vignette", false),
			bool(properties, consts, "underwaterOverlay", false),
			bool(properties, consts, "rain.depth", false),
			bool(properties, consts, "beacon.beam.depth", false),
			clouds(properties.get("clouds")),
			SEPARATE_AO && bool(properties, consts, "separateAo", false),
			!OLD_LIGHTING || bool(properties, consts, "oldLighting", false),
			particles(properties));
	}

	private static boolean bool(PackProperties properties, Map<String, String> consts, String key, boolean fallback) {
		boolean fromProperties = properties.getBoolean(key, fallback);
		if (properties.get(key) != null) return fromProperties;
		String c = consts.get(key);
		if (c == null) return fallback;
		return switch (c.strip().toLowerCase(Locale.ROOT)) {
			case "true", "on" -> true;
			case "false", "off" -> false;
			default -> fallback;
		};
	}

	private static Particles particles(PackProperties properties) {
		Particles out = Particles.UNSET;
		if (properties.getBoolean("separateEntityDraws", false)) out = Particles.MIXED;
		if (out == Particles.UNSET && properties.getBoolean("particles.before.deferred", false)) out = Particles.BEFORE;
		String value = properties.get("particles.ordering");
		if (value != null) {
			try {
				out = Particles.valueOf(value.strip().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				out = Particles.UNSET;
			}
		}
		return out;
	}

	private static Clouds clouds(@Nullable String value) {
		if (value == null) return Clouds.DEFAULT;
		return switch (value.strip().toLowerCase(Locale.ROOT)) {
			case "off" -> Clouds.OFF;
			case "fast" -> Clouds.FAST;
			case "fancy" -> Clouds.FANCY;
			default -> Clouds.DEFAULT;
		};
	}
}
