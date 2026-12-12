package com.afterburner.client.render;

import java.util.function.Supplier;

public final class CheckCounter {
	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("afterburner");
	private final String name;
	private long compared, different, next;
	private boolean first = true;

	public CheckCounter(String name) {
		this.name = name;
	}

	public void same() {
		compared++;
		tick();
	}

	public void differs(Supplier<String> detail) {
		compared++;
		different++;
		if (first || different % 1000 == 0) {
			first = false;
			LOGGER.warn("Afterburner check {}: difference #{}: {}", name, different, detail.get());
		}
		tick();
	}

	private void tick() {
		long now = System.nanoTime();
		if (now - next >= 0) {
			next = now + 10_000_000_000L;
			LOGGER.info("Afterburner check {}: {} compared, {} different", name, compared, different);
		}
	}

	public long compared() {
		return compared;
	}

	public long different() {
		return different;
	}
}
