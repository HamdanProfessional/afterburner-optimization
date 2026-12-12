package com.afterburner.entity;

import com.afterburner.Afterburner;
import com.afterburner.Platform;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

public final class DimensionSettings {
	private static final Path CONFIG = Platform.configDir().resolve("afterburner-dimensions.properties");
	private static final String TEMPLATE = """
			# Afterburner: settings by dimension. <dimension> is overworld, the_nether, the_end, a full id such as mymod:mine, or
			# default (any dimension without a line of its own). A dimension without a line keeps vanilla's behavior. Each setting
			# only matters when the switch it belongs to is on in the settings screen or afterburner.properties.
			#
			# -- Dropped items (switch dimensionItems, off by default) --
			#   <dimension>.itemLifetimeTicks   how long a dropped item lasts, in ticks (vanilla 6000 = 5 minutes), 60 to 72000
			#   <dimension>.itemMergeRadius     how close dropped items must be to merge, in blocks (vanilla 0.5), 0.5 to 8
			#   <dimension>.itemsPerChunk       the most item entities one chunk may hold: past it the oldest are removed (0 = no limit)
			# An item whose lifespan another mod or a command set is left alone. Item farms that leave items lying around for a
			# while (gold farms in the Nether, for instance) may need a longer lifetime or no limit: change the lines below for them.
			the_nether.itemLifetimeTicks=3000
			the_nether.itemMergeRadius=1.5
			the_end.itemLifetimeTicks=3000
			the_end.itemMergeRadius=1.5
			#overworld.itemLifetimeTicks=6000
			#default.itemsPerChunk=200
			#
			# -- Slower AI for mobs far from players (switch farMobAi, off by default) --
			#   <dimension>.farMobAiDistance      blocks from the nearest player up to which mobs think every tick (default 48)
			#   <dimension>.farMobAiMaxInterval   the most ticks between a far mob's decisions (default 10)
			the_nether.farMobAiDistance=32
			the_end.farMobAiDistance=32
			""";

	private static final Map<String, Double> CACHE = new ConcurrentHashMap<>();
	private static volatile Properties properties;

	private DimensionSettings() {
	}

	public static double get(Level level, String key, double vanilla, double min, double max) {
		String id = level.dimension().identifier().toString();
		return CACHE.computeIfAbsent(id + "|" + key, k -> Math.max(min, Math.min(max, read(id, key, vanilla))));
	}

	private static double read(String id, String key, double vanilla) {
		Properties p = properties();
		String path = id.startsWith("minecraft:") ? id.substring(10) : id;
		for (String dimension : new String[]{id, path, "default"}) {
			String text = p.getProperty(dimension + "." + key);
			if (text == null) continue;
			try {
				return Double.parseDouble(text.trim());
			} catch (NumberFormatException e) {
				Afterburner.LOGGER.warn("afterburner-dimensions.properties: {}.{}={} is not a number, using {}", dimension, key, text, vanilla);
				return vanilla;
			}
		}
		return vanilla;
	}

	private static Properties properties() {
		Properties p = properties;
		if (p != null) return p;
		synchronized (DimensionSettings.class) {
			if (properties != null) return properties;
			p = new Properties();
			try {
				if (Files.notExists(CONFIG)) {
					Files.createDirectories(CONFIG.getParent());
					Files.writeString(CONFIG, TEMPLATE, StandardCharsets.UTF_8);
				}
				try (Reader reader = Files.newBufferedReader(CONFIG, StandardCharsets.UTF_8)) {
					p.load(reader);
				}
			} catch (IOException | IllegalArgumentException e) {
				Afterburner.LOGGER.warn("Could not read {}: {}; every dimension keeps vanilla's behavior", CONFIG.getFileName(), e.toString());
				p = new Properties();
			}
			properties = p;
			return p;
		}
	}
}
