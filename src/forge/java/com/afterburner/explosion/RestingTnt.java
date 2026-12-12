package com.afterburner.explosion;

import com.afterburner.Afterburner;
import com.afterburner.collision.SectionRegion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

public final class RestingTnt {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkRestingTnt");
	private static final AtomicLong REUSED = new AtomicLong();
	private static final AtomicLong WORKED_OUT = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();
	private static long nextReport = 20_000;

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(summary()), "afterburner-tnt-check"));
	}

	private RestingTnt() {
	}

	public static final class Cache {
		private boolean valid;
		private double minX, minY, minZ, maxX, maxY, maxZ, dx, dy, dz;
		private Vec3 result;
		private SectionRegion.Snapshot region;
	}

	public interface Holder {
		Cache afterburner$tntCache();
	}

	public static Vec3 collide(PrimedTnt tnt, Vec3 delta, Function<Vec3, Vec3> original) {
		if (!(tnt.level() instanceof ServerLevel level) || tnt.getClass() != PrimedTnt.class || tnt.maxUpStep() != 0.0F
				|| tnt.noPhysics || delta.lengthSqr() == 0.0) {
			return original.apply(delta);
		}
		Cache cache = ((Holder) tnt).afterburner$tntCache();
		AABB box = tnt.getBoundingBox();
		boolean same = cache.valid && cache.minX == box.minX && cache.minY == box.minY && cache.minZ == box.minZ
				&& cache.maxX == box.maxX && cache.maxY == box.maxY && cache.maxZ == box.maxZ
				&& cache.dx == delta.x && cache.dy == delta.y && cache.dz == delta.z;
		AABB reach = box.expandTowards(delta);
		if (same && cache.region.stillValid() && level.getEntityCollisions(tnt, reach).isEmpty() && !level.getWorldBorder().isInsideCloseToBorder(tnt, reach)) {
			Vec3 reused = cache.result;
			if (CHECK) {
				Vec3 fresh = original.apply(delta);
				boolean equal = bits(fresh.x) == bits(reused.x) && bits(fresh.y) == bits(reused.y) && bits(fresh.z) == bits(reused.z);
				result(equal, tnt, "reused " + reused + " but worked out " + fresh);
				return fresh;
			}
			return reused;
		}
		Vec3 result = original.apply(delta);
		cache.valid = false;
		int x0 = Mth.floor(reach.minX - 1.0E-7) - 1, x1 = Mth.floor(reach.maxX + 1.0E-7) + 1;
		int y0 = Mth.floor(reach.minY - 1.0E-7) - 1, y1 = Mth.floor(reach.maxY + 1.0E-7) + 1;
		int z0 = Mth.floor(reach.minZ - 1.0E-7) - 1, z1 = Mth.floor(reach.maxZ + 1.0E-7) + 1;
		SectionRegion region = SectionRegion.of(level, x0, y0, z0, x1, y1, z1);
		if (region != null && !region.hasShulkerBox() && !region.hasMovingPiston()
				&& level.getEntityCollisions(tnt, reach).isEmpty() && !level.getWorldBorder().isInsideCloseToBorder(tnt, reach)) {
			cache.minX = box.minX;
			cache.minY = box.minY;
			cache.minZ = box.minZ;
			cache.maxX = box.maxX;
			cache.maxY = box.maxY;
			cache.maxZ = box.maxZ;
			cache.dx = delta.x;
			cache.dy = delta.y;
			cache.dz = delta.z;
			cache.result = result;
			cache.region = region.snapshot();
			cache.valid = true;
			if (CHECK) WORKED_OUT.incrementAndGet();
		}
		return result;
	}

	private static long bits(double d) {
		return Double.doubleToRawLongBits(d);
	}

	private static void result(boolean same, Entity tnt, String what) {
		long n = REUSED.incrementAndGet();
		if (!same && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Resting TNT check failed at {}: {}", tnt.position(), what);
		}
		if (n >= nextReport) {
			nextReport = n + 20_000;
			Afterburner.LOGGER.info(summary());
		}
	}

	public static String summary() {
		return "Resting TNT check: " + String.format("%,d", REUSED.get()) + " reused answers compared, " + WRONG.get() + " different (" + String.format("%,d", WORKED_OUT.get()) + " remembered)";
	}
}
