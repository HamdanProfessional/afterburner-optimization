package com.afterburner.chunk;

import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

public final class RegionDeflate {
	private static final class Holder {
		Deflater deflater;
		boolean busy;
	}

	private static final ThreadLocal<Holder> HOLDER = ThreadLocal.withInitial(Holder::new);

	private RegionDeflate() {
	}

	public static int level(boolean fast) {
		if (!fast) return Deflater.DEFAULT_COMPRESSION;
		int level = Integer.getInteger("afterburner.regionDeflateLevel", 3);
		return level < 1 || level > 9 ? Deflater.DEFAULT_COMPRESSION : level;
	}

	public static OutputStream wrap(OutputStream out, int level) {
		Holder holder = HOLDER.get();
		if (holder.busy) {
			Deflater own = new Deflater(level);
			return new DeflaterOutputStream(out, own, 512) {
				private boolean closed;

				@Override
				public void close() throws IOException {
					if (closed) return;
					closed = true;
					try {
						super.close();
					} finally {
						own.end();
					}
				}
			};
		}
		if (holder.deflater == null) holder.deflater = new Deflater(level);
		else {
			holder.deflater.reset();
			holder.deflater.setLevel(level);
		}
		holder.busy = true;
		Deflater deflater = holder.deflater;
		return new DeflaterOutputStream(out, deflater, 512) {
			private boolean closed;

			@Override
			public void close() throws IOException {
				if (closed) return;
				closed = true;
				try {
					super.close();
				} finally {
					holder.busy = false;
				}
			}
		};
	}
}
