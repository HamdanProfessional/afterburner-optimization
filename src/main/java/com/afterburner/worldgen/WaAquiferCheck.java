package com.afterburner.worldgen;

import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WaAquiferCheck {
	public static final boolean COLUMNS = !"false".equalsIgnoreCase(System.getProperty("afterburner.aquiferColumns"));
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkAquifer");
	private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-aquifer-check"));
	}

	private WaAquiferCheck() {
	}

	public static String summary() {
		return "aquifer check: " + String.format("%,d", CHECKED.get()) + " calls compared, " + DIFFERENT.get() + " different";
	}

	public static void compared(int x, int y, int z, double density, BlockState fast, boolean fastFlag, BlockState vanilla, boolean vanillaFlag) {
		long n = CHECKED.incrementAndGet();
		if (fast != vanilla || fastFlag != vanillaFlag) {
			if (DIFFERENT.incrementAndGet() == 1) {
				LOGGER.error("Afterburner aquifer check: first difference at {} {} {} density {}: {} / {} vs vanilla {} / {}", x, y, z, density, fast, fastFlag, vanilla, vanillaFlag);
			}
		}
		if (n % 5_000_000 == 0) LOGGER.info("Afterburner {}", summary());
	}

	public static void badLocation(int gx, int gy, int gz) {
		DIFFERENT.incrementAndGet();
		LOGGER.error("Afterburner aquifer check: cached pocket position differs at cell {} {} {}", gx, gy, gz);
	}
}
