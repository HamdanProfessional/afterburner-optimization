package com.afterburner.client.texture;

import com.afterburner.Mobile;
import com.afterburner.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class TextureCap {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final Path CONFIG = Platform.configDir().resolve("afterburner-texture.properties");
	public static final int[] CHOICES = {0, 512, 256, 128, 64};
	public static final int DEFAULT = Mobile.ACTIVE ? 128 : 0;

	private static volatile int cap = read();

	private TextureCap() {
	}

	public static int cap() {
		return cap;
	}

	public static void set(int pixels) {
		if (pixels == cap) return;
		cap = pixels;
		save();
	}

	private static int read() {
		String flag = System.getProperty("afterburner.textureCap");
		Properties p = new Properties();
		p.setProperty("maxSize", Integer.toString(DEFAULT));
		if (Files.exists(CONFIG)) {
			try (Reader in = Files.newBufferedReader(CONFIG, StandardCharsets.UTF_8)) {
				p.load(in);
			} catch (IOException | IllegalArgumentException e) {
				return DEFAULT;
			}
		}
		try {
			int pixels = Integer.parseInt((flag != null ? flag : p.getProperty("maxSize")).strip());
			for (int choice : CHOICES) if (choice == pixels) return pixels;
			return flag != null && pixels > 0 ? pixels : DEFAULT;
		} catch (NumberFormatException e) {
			return DEFAULT;
		}
	}

	private static void save() {
		Properties p = new Properties();
		p.setProperty("maxSize", Integer.toString(cap));
		try (Writer out = Files.newBufferedWriter(CONFIG, StandardCharsets.UTF_8)) {
			p.store(out, "Afterburner texture size cap: longest side of a block, item or particle texture, in pixels. 0 (no cap) or one of 512, 256, 128, 64");
		} catch (IOException e) {
			LOGGER.warn("[Afterburner] Couldn't save {}: {}", CONFIG, e.toString());
		}
	}
}
