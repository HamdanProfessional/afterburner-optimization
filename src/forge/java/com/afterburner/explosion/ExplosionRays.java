package com.afterburner.explosion;

import com.afterburner.Afterburner;
import com.afterburner.mixin.explosion.EntityCalculatorAccessor;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EntityBasedExplosionDamageCalculator;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

public final class ExplosionRays {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkExplosions");
	private static final int RAYS = 1352;
	private static final Spot OUTSIDE = new Spot(null, null, false, 0.0F);
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();

	private ExplosionRays() {
	}

	public static boolean cacheable(ExplosionDamageCalculator calculator) {
		if (!calculator.getClass().getName().startsWith("net.minecraft.")) return false;
		return !(calculator instanceof EntityBasedExplosionDamageCalculator)
				|| ((EntityCalculatorAccessor) calculator).afterburner$source().getClass().getName().startsWith("net.minecraft.");
	}

	public static List<BlockPos> explodedPositions(Explosion explosion, ServerLevel level, Vec3 center, float radius, ExplosionDamageCalculator calculator) {
		if (!CHECK) return cached(explosion, level, center, radius, calculator, null);
		float[] chance = new float[RAYS];
		for (int i = 0; i < RAYS; i++) chance[i] = level.getRandom().nextFloat();
		List<BlockPos> blown = cached(explosion, level, center, radius, calculator, chance);
		List<BlockPos> vanilla = vanilla(explosion, level, center, radius, calculator, chance);
		CHECKED.incrementAndGet();
		if (!vanilla.equals(blown) && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Explosion check failed at {}: {} blocks, vanilla {}", center, blown.size(), vanilla.size());
		}
		return blown;
	}

	private static List<BlockPos> cached(Explosion explosion, ServerLevel level, Vec3 center, float radius, ExplosionDamageCalculator calculator, float @Nullable [] chance) {
		Set<BlockPos> toBlowSet = new HashSet<>();
		Long2ObjectOpenHashMap<Spot> spots = new Long2ObjectOpenHashMap<>(2048);
		int ray = 0;
		for (int xx = 0; xx < 16; xx++) {
			for (int yy = 0; yy < 16; yy++) {
				for (int zz = 0; zz < 16; zz++) {
					if (xx == 0 || xx == 15 || yy == 0 || yy == 15 || zz == 0 || zz == 15) {
						double xd = xx / 15.0F * 2.0F - 1.0F;
						double yd = yy / 15.0F * 2.0F - 1.0F;
						double zd = zz / 15.0F * 2.0F - 1.0F;
						double d = Math.sqrt(xd * xd + yd * yd + zd * zd);
						xd /= d;
						yd /= d;
						zd /= d;
						float remainingPower = radius * (0.7F + (chance != null ? chance[ray++] : level.getRandom().nextFloat()) * 0.6F);
						double xp = center.x;
						double yp = center.y;
						double zp = center.z;

						while (remainingPower > 0.0F) {
							int x = Mth.floor(xp), y = Mth.floor(yp), z = Mth.floor(zp);
							long key = BlockPos.asLong(x, y, z);
							Spot spot = spots.get(key);
							if (spot == null) {
								BlockPos pos = new BlockPos(x, y, z);
								BlockState block = level.getBlockState(pos);
								FluidState fluid = level.getFluidState(pos);
								if (!level.isInWorldBounds(pos)) {
									spot = OUTSIDE;
								} else {
									Optional<Float> resistance = calculator.getBlockExplosionResistance(explosion, level, pos, block, fluid);
									spot = new Spot(pos, block, resistance.isPresent(), resistance.orElse(0.0F));
								}
								spots.put(key, spot);
							}
							if (spot == OUTSIDE) {
								break;
							}

							if (spot.resists) {
								remainingPower -= (spot.resistance + 0.3F) * 0.3F;
							}

							if (remainingPower > 0.0F && !spot.blown && calculator.shouldBlockExplode(explosion, level, spot.pos, spot.block, remainingPower)) {
								toBlowSet.add(spot.pos);
								spot.blown = true;
							}

							xp += xd * 0.3F;
							yp += yd * 0.3F;
							zp += zd * 0.3F;
							remainingPower -= 0.22500001F;
						}
					}
				}
			}
		}
		return new ObjectArrayList<>(toBlowSet);
	}

	private static List<BlockPos> vanilla(Explosion explosion, ServerLevel level, Vec3 center, float radius, ExplosionDamageCalculator calculator, float[] chance) {
		Set<BlockPos> toBlowSet = new HashSet<>();
		int ray = 0;
		for (int xx = 0; xx < 16; xx++) {
			for (int yy = 0; yy < 16; yy++) {
				for (int zz = 0; zz < 16; zz++) {
					if (xx == 0 || xx == 15 || yy == 0 || yy == 15 || zz == 0 || zz == 15) {
						double xd = xx / 15.0F * 2.0F - 1.0F;
						double yd = yy / 15.0F * 2.0F - 1.0F;
						double zd = zz / 15.0F * 2.0F - 1.0F;
						double d = Math.sqrt(xd * xd + yd * yd + zd * zd);
						xd /= d;
						yd /= d;
						zd /= d;
						float remainingPower = radius * (0.7F + chance[ray++] * 0.6F);
						double xp = center.x;
						double yp = center.y;
						double zp = center.z;

						while (remainingPower > 0.0F) {
							BlockPos pos = BlockPos.containing(xp, yp, zp);
							BlockState block = level.getBlockState(pos);
							FluidState fluid = level.getFluidState(pos);
							if (!level.isInWorldBounds(pos)) {
								break;
							}

							Optional<Float> resistance = calculator.getBlockExplosionResistance(explosion, level, pos, block, fluid);
							if (resistance.isPresent()) {
								remainingPower -= (resistance.get() + 0.3F) * 0.3F;
							}

							if (remainingPower > 0.0F && calculator.shouldBlockExplode(explosion, level, pos, block, remainingPower)) {
								toBlowSet.add(pos);
							}

							xp += xd * 0.3F;
							yp += yd * 0.3F;
							zp += zd * 0.3F;
							remainingPower -= 0.22500001F;
						}
					}
				}
			}
		}
		return new ObjectArrayList<>(toBlowSet);
	}

	public static long[] compare(Explosion explosion, ServerLevel level, Vec3 center, float radius, ExplosionDamageCalculator calculator,
			java.util.Random random, boolean vanillaFirst) {
		float[] chance = new float[RAYS];
		for (int i = 0; i < RAYS; i++) chance[i] = random.nextFloat();
		long[] nanos = new long[2];
		List<BlockPos> blown = null, vanilla = null;
		for (int pass = 0; pass < 2; pass++) {
			boolean ours = (pass == 0) != vanillaFirst;
			long start = System.nanoTime();
			if (ours) blown = cached(explosion, level, center, radius, calculator, chance);
			else vanilla = vanilla(explosion, level, center, radius, calculator, chance);
			nanos[ours ? 0 : 1] = System.nanoTime() - start;
		}
		return new long[] {nanos[0], nanos[1], blown.equals(vanilla) ? 1 : 0};
	}

	public static String summary() {
		return "Explosion check: " + String.format("%,d", CHECKED.get()) + " compared, " + WRONG.get() + " different";
	}

	private static final class Spot {
		final BlockPos pos;
		final BlockState block;
		final boolean resists;
		final float resistance;
		boolean blown;

		Spot(BlockPos pos, BlockState block, boolean resists, float resistance) {
			this.pos = pos;
			this.block = block;
			this.resists = resists;
			this.resistance = resistance;
		}
	}
}
