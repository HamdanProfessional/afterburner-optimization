package com.afterburner.collision;

import com.afterburner.Afterburner;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

public final class CollisionCheck {
	public static final boolean ENABLED = Boolean.getBoolean("afterburner.checkCollisions");
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();

	static {
		if (ENABLED) Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			Afterburner.LOGGER.info(summary());
			try {
				new FileOutputStream(FileDescriptor.out).write((summary() + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
			} catch (IOException e) {
			}
		}, "afterburner-collision-check"));
	}

	private CollisionCheck() {
	}

	public static void result(String what, boolean same, Object details) {
		CHECKED.incrementAndGet();
		if (!same && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Collision check failed ({}): {}", what, details);
		}
	}

	public static String summary() {
		return "collision check: " + String.format("%,d", CHECKED.get()) + " compared, " + WRONG.get() + " different";
	}
}
