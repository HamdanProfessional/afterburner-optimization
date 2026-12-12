package com.afterburner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public final class Settings {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final Path FILE = Platform.configDir().resolve("afterburner.properties");
	private static final Properties values = new Properties();
	private static boolean loaded;

	private Settings() {
	}

	public static synchronized boolean get(Features f) {
		load();
		String value = values.getProperty(f.key());
		return value == null ? f.defaultOn() : !"false".equalsIgnoreCase(value.trim());
	}

	public static synchronized void set(String key, boolean on) {
		load();
		values.setProperty(key, Boolean.toString(on));
	}

	private static void load() {
		if (loaded) return;
		loaded = true;
		if (Files.exists(FILE)) {
			try (Reader in = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
				values.load(in);
			} catch (IOException | IllegalArgumentException e) {
				LOGGER.warn("Couldn't read {}, every optimization stays as it starts: {}", FILE, e.toString());
				values.clear();
				return;
			}
			for (Features f : Features.values()) {
				if (f.inThisBuild() && !values.containsKey(f.key())) {
					save();
					return;
				}
			}
		} else {
			save();
		}
	}

	public static synchronized void save() {
		load();
		List<String> lines = new ArrayList<>();
		lines.add("# Afterburner settings: true = on, false = off. Also in game: Options > Video Settings > Afterburner.");
		lines.add("# Read when the game or server starts, so restart after changing this file.");
		lines.add("# On a server only the \"server and client\" ones do anything. In singleplayer all of them do.");
		if (Mobile.ACTIVE) lines.add("# On a phone or tablet occlusion culling and entity culling start off; they can be turned on.");
		Features.Group group = null;
		for (Features f : Features.values()) {
			if (!f.inThisBuild()) continue;
			if (f.group() != group) {
				group = f.group();
				lines.add("");
				lines.add("# " + group.title);
			}
			lines.add("# " + f.label() + " (" + f.group().side + ")");
			lines.add(f.key() + "=" + get(f));
		}
		try {
			Files.createDirectories(FILE.getParent());
			Files.write(FILE, lines, StandardCharsets.UTF_8);
		} catch (IOException e) {
			LOGGER.warn("Couldn't save {}: {}", FILE, e.toString());
		}
	}
}
