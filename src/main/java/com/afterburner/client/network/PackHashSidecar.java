package com.afterburner.client.network;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

public final class PackHashSidecar {
	private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner");
	private static final String MAGIC = "afterburner-packhash-1";

	public interface FullCheck {
		boolean run(Path file, HashFunction fn, HashCode expected) throws IOException;
	}

	private PackHashSidecar() {
	}

	public static Path sidecarOf(Path file) {
		return file.resolveSibling(file.getFileName() + ".abhash");
	}

	public static boolean check(Path file, HashFunction fn, HashCode expected, FullCheck full) throws IOException {
		if (!Files.isRegularFile(file)) return full.run(file, fn, expected);
		if (recorded(file, fn, expected)) return true;
		boolean ok = full.run(file, fn, expected);
		if (ok) write(file, fn, expected);
		return ok;
	}

	public static void restamp(Path file) {
		try {
			Path side = sidecarOf(file);
			if (!Files.isRegularFile(side)) return;
			List<String> lines = Files.readAllLines(side, StandardCharsets.UTF_8);
			if (lines.size() != 5 || !MAGIC.equals(lines.get(0))) return;
			write(file, lines.get(1), lines.get(2));
		} catch (IOException | RuntimeException e) {
			LOGGER.debug("Pack hash record not refreshed for {}", file, e);
		}
	}

	private static boolean recorded(Path file, HashFunction fn, HashCode expected) {
		try {
			Path side = sidecarOf(file);
			if (!Files.isRegularFile(side)) return false;
			List<String> lines = Files.readAllLines(side, StandardCharsets.UTF_8);
			if (lines.size() != 5 || !MAGIC.equals(lines.get(0))) return false;
			if (!lines.get(1).equals(fn.toString()) || !lines.get(2).equals(expected.toString())) return false;
			long size = Long.parseLong(lines.get(3));
			long mtime = Long.parseLong(lines.get(4));
			return size == Files.size(file) && mtime == Files.getLastModifiedTime(file).toMillis();
		} catch (IOException | RuntimeException e) {
			return false;
		}
	}

	private static void write(Path file, HashFunction fn, HashCode hash) {
		write(file, fn.toString(), hash.toString());
	}

	private static void write(Path file, String fnName, String hash) {
		try {
			Path side = sidecarOf(file);
			Path tmp = file.resolveSibling(file.getFileName() + ".abhash.tmp");
			String text = MAGIC + "\n" + fnName + "\n" + hash + "\n" + Files.size(file) + "\n" + Files.getLastModifiedTime(file).toMillis() + "\n";
			Files.writeString(tmp, text, StandardCharsets.UTF_8);
			Files.move(tmp, side, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException | RuntimeException e) {
			LOGGER.debug("Pack hash record not written for {}", file, e);
		}
	}
}
