package com.afterburner.tick;

import com.afterburner.Afterburner;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public interface RuleIndex {
	AtomicInteger NEXT = new AtomicInteger();

	int afterburner$ruleIndex();

	final class Check {
		public static final boolean ON = Boolean.getBoolean("afterburner.checkGameRules");
		private static final AtomicLong COMPARED = new AtomicLong(), DIFFERENT = new AtomicLong();

		static {
			if (ON) Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("[afterburner] " + summary()), "Afterburner game rule check"));
		}

		private Check() {
		}

		public static void compared(Object remembered, Object looked) {
			long n = COMPARED.incrementAndGet();
			if (remembered != looked && DIFFERENT.incrementAndGet() <= 20) {
				Afterburner.LOGGER.error("Game rule check failed: remembered {} but the rules hold {}", remembered, looked);
			}
			if (n == 1 || n % 1_000_000 == 0) Afterburner.LOGGER.info(summary());
		}

		public static String summary() {
			return "game rule check: " + String.format("%,d", COMPARED.get()) + " compared, " + DIFFERENT.get() + " different";
		}
	}
}
