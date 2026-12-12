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

	public boolean skipExtract(boolean on, @Nullable Object screen, @Nullable Object level, @Nullable Object dimension, boolean overlay, int width, int height, long now) {
		return on && !overlay && this.valid && this.lastBlur && screen != null && screen == this.lastScreen
			&& level != null && level == this.level && dimension == this.dimension
			&& width == this.width && height == this.height && fresh(now);
	}

	public Verdict decide(boolean on, boolean blur, boolean blocked, boolean forced, @Nullable Object screen, @Nullable Object level, @Nullable Object dimension, int width, int height, long now) {
		if (forced && this.valid) return Verdict.FROZEN;
		if (!on || blocked || !blur || screen == null || level == null || width <= 0 || height <= 0) {
			this.lastBlur = false;
			this.lastScreen = null;
			this.invalidate();
			return Verdict.LIVE;
		}
		this.lastBlur = true;
		this.lastScreen = screen;
		if (this.valid && level == this.level && dimension == this.dimension && width == this.width && height == this.height && fresh(now)) {
			return Verdict.FROZEN;
		}
		return Verdict.CAPTURE;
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
