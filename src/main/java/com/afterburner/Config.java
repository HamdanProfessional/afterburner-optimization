package com.afterburner;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import net.minecraft.launchwrapper.Launch;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class Config {
	private static final Logger LOGGER = LogManager.getLogger("Afterburner");
	private static Config instance;

	private final Map<Features, Boolean> values = new EnumMap<>(Features.class);

	private Config() {
	}

	public static synchronized Config get() {
		if (instance == null) {
			instance = new Config();
			instance.load(file());
		}
		return instance;
	}

	private static File file() {
		File home = Launch.minecraftHome != null ? Launch.minecraftHome : new File(".");
		return new File(new File(home, "config"), "afterburner.properties");
	}

	public boolean enabled(Features feature) {
		String override = System.getProperty("afterburner." + feature.key);
		if (override != null) return Boolean.parseBoolean(override);
		Boolean value = values.get(feature);
		return value != null ? value : feature.defaultOn();
	}

	private void load(File file) {
		Properties props = new Properties();
		boolean missing = !file.isFile();
		if (!missing) {
			try (InputStream in = Files.newInputStream(file.toPath());
				 Reader reader = new java.io.InputStreamReader(in, StandardCharsets.UTF_8)) {
				props.load(reader);
			} catch (IOException | IllegalArgumentException e) {
				LOGGER.warn("Couldn't read {}, using the defaults", file, e);
			}
		}
		for (Features f : Features.values()) {
			String v = props.getProperty(f.key);
			if (v == null) {
				missing = true;
			} else {
				values.put(f, Boolean.parseBoolean(v.trim()));
			}
		}
		if (missing) save(file);
	}

	private void save(File file) {
		StringBuilder out = new StringBuilder();
		out.append("# Afterburner for Minecraft 1.12.2. Each optimization can be turned off here (false); changes apply from the next start.\n");
		for (Features.Group group : Features.Group.values()) {
			boolean header = false;
			for (Features f : Features.values()) {
				if (f.group != group) continue;
				if (!header) {
					out.append('\n').append("# ").append(group.name().toLowerCase(java.util.Locale.ROOT)).append('\n');
					header = true;
				}
				out.append("# ").append(f.description).append('\n');
				boolean on = values.containsKey(f) ? values.get(f) : f.defaultOn();
				out.append(f.key).append('=').append(on).append('\n');
			}
		}
		try {
			Files.createDirectories(file.getParentFile().toPath());
			try (OutputStream os = Files.newOutputStream(file.toPath());
				 Writer w = new java.io.OutputStreamWriter(os, StandardCharsets.UTF_8)) {
				w.write(out.toString());
			}
		} catch (IOException e) {
			LOGGER.warn("Couldn't write {}", file, e);
		}
	}
}
