package com.afterburner.client.render;

import org.jspecify.annotations.Nullable;

public final class MenuFreezeRule {
	public enum Verdict {
		LIVE,
		CAPTURE,
		FROZEN
	}

	private final long refreshNanos;
	private boolean valid;
	private @Nullable Object level, dimension;
	private int width, height;
	private long capturedAt;
	private boolean lastBlur;
	private @Nullable Object lastScreen;

	public MenuFreezeRule(long refreshNanos) {
		this.refreshNanos = refreshNanos;
	}

	public boolean valid() {
		return this.valid;
	}

	public void invalidate() {
		this.valid = false;
		this.level = this.dimension = null;
	}

	private boolean fresh(long now) {
		return this.refreshNanos <= 0 || now - this.capturedAt < this.refreshNanos;
	}

	public Verdict early(boolean on, boolean blocked, @Nullable Object screen, @Nullable Object level, @Nullable Object dimension, int width, int height, long now) {
		if (!on || blocked || screen == null || level == null || width <= 0 || height <= 0 || !this.lastBlur || screen != this.lastScreen) {
			if (this.valid && (!on || blocked || screen == null || level == null || screen != this.lastScreen)) this.invalidate();
			return Verdict.LIVE;
		}
		if (this.valid && level == this.level && dimension == this.dimension && width == this.width && height == this.height && fresh(now)) {
			return Verdict.FROZEN;
		}
		return Verdict.CAPTURE;
	}

	public void learn(boolean blur, @Nullable Object screen) {
		if (blur && screen != null) {
			if (screen != this.lastScreen) this.invalidate();
			this.lastBlur = true;
			this.lastScreen = screen;
		} else {
			this.lastBlur = false;
			this.lastScreen = null;
			this.invalidate();
		}
	}

	public void captured(@Nullable Object level, @Nullable Object dimension, int width, int height, long now) {
		this.valid = true;
		this.level = level;
		this.dimension = dimension;
		this.width = width;
		this.height = height;
		this.capturedAt = now;
	}
}
