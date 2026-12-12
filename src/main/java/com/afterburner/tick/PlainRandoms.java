package com.afterburner.tick;

import com.afterburner.Afterburner;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

import java.util.concurrent.atomic.AtomicLong;

public final class PlainRandoms {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkRandomThreads");
	private static final AtomicLong CLASHES = new AtomicLong();

	private PlainRandoms() {
	}

	public static RandomSource create() {
		long seed = RandomSupport.generateUniqueSeed();
		return CHECK ? new Watched(seed) : new SingleThreadedRandomSource(seed);
	}

	public static String summary() {
		return "random thread check: " + CLASHES.get() + " clashes";
	}

	private static final class Watched extends SingleThreadedRandomSource {
		private volatile Thread using;

		Watched(long seed) {
			super(seed);
		}

		@Override
		public int next(int bits) {
			Thread me = Thread.currentThread();
			Thread other = using;
			if (other != null && other != me && CLASHES.incrementAndGet() <= 10) {
				Afterburner.LOGGER.error("Random check: {} and {} draw from one random source at the same moment", me.getName(), other.getName(), new Throwable());
			}
			using = me;
			try {
				return super.next(bits);
			} finally {
				using = null;
			}
		}
	}
}
