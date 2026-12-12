package com.afterburner.worldgen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class CheckReports {
	private CheckReports() {
	}

	static void write(String text) {
		try {
			Files.writeString(Path.of("afterburner-checks.txt"), text + System.lineSeparator(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException ignored) {
		}
	}
}
