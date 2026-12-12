package com.afterburner.world;

import com.afterburner.Features;
import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

public final class RegionDeflate {
	private static final ThreadLocal<Kept> KEPT = new ThreadLocal<>();

	private RegionDeflate() {
	}

	public static DeflaterOutputStream stream(OutputStream out) {
		return stream(out, Level.VALUE);
	}

	static DeflaterOutputStream stream(OutputStream out, int level) {
		Kept kept = KEPT.get();
		if (kept == null) {
			kept = new Kept(level);
			KEPT.set(kept);
		}
		if (kept.inUse || kept.level != level) return new OwnDeflater(out, level);
		kept.inUse = true;
		kept.deflater.reset();
		return new Reused(out, kept);
	}

	private static final class Level {
		static final int VALUE = Features.FAST_REGION_DEFLATE.enabled()
				? Math.max(1, Math.min(9, Integer.getInteger("afterburner.regionDeflateLevel", 3))) : Deflater.DEFAULT_COMPRESSION;
	}

	private static final class Kept {
		final int level;
		final Deflater deflater;
		boolean inUse;

		Kept(int level) {
			this.level = level;
			this.deflater = new Deflater(level);
		}
	}

	private static final class Reused extends DeflaterOutputStream {
		private final Kept kept;
		private boolean done;

		Reused(OutputStream out, Kept kept) {
			super(out, kept.deflater, 512);
			this.kept = kept;
		}

		@Override
		public void close() throws IOException {
			if (done) return;
			done = true;
			try {
				super.close();
			} finally {
				kept.deflater.reset();
				kept.inUse = false;
			}
		}
	}

	private static final class OwnDeflater extends DeflaterOutputStream {
		private boolean done;

		OwnDeflater(OutputStream out, int level) {
			super(out, new Deflater(level), 512);
		}

		@Override
		public void close() throws IOException {
			if (done) return;
			done = true;
			try {
				super.close();
			} finally {
				def.end();
			}
		}
	}
}
