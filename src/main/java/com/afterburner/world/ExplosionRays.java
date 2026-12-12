package com.afterburner.world;

import com.afterburner.Afterburner;
import com.google.common.collect.Sets;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

public final class ExplosionRays {
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkExplosions");
	private static final int RAYS = 1352;
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();
	private static final AtomicLong OURS_NANOS = new AtomicLong();
	private static final AtomicLong VANILLA_NANOS = new AtomicLong();

	private ExplosionRays() {
	}

	private static final class Spot {
		final BlockPos pos;
		final IBlockState state;
		final boolean resists;
		final float resistance;
		boolean blown;

		Spot(BlockPos pos, IBlockState state, boolean resists, float resistance) {
			this.pos = pos;
			this.state = state;
			this.resists = resists;
			this.resistance = resistance;
		}
	}

	public static boolean cacheable(Explosion explosion, Entity exploder) {
		return explosion.getClass() == Explosion.class && (exploder == null || exploder.getClass().getName().startsWith("net.minecraft."));
	}

	public static Set<BlockPos> blocks(Explosion explosion, World world, double x, double y, double z, float size, Entity exploder) {
		if (!CHECK) return cached(explosion, world, x, y, z, size, exploder, null);
		float[] chance = new float[RAYS];
		for (int i = 0; i < RAYS; i++) chance[i] = world.rand.nextFloat();
		long t0 = System.nanoTime();
		Set<BlockPos> blown = cached(explosion, world, x, y, z, size, exploder, chance);
		long t1 = System.nanoTime();
		Set<BlockPos> vanilla = vanilla(explosion, world, x, y, z, size, exploder, chance);
		long t2 = System.nanoTime();
		OURS_NANOS.addAndGet(t1 - t0);
		VANILLA_NANOS.addAndGet(t2 - t1);
		CHECKED.incrementAndGet();
		if (!vanilla.equals(blown) || !java.util.Arrays.equals(vanilla.toArray(), blown.toArray())) {
			if (WRONG.incrementAndGet() <= 20) {
				Afterburner.LOGGER.error("Explosion check failed at {} {} {}: {} blocks, vanilla {}", x, y, z, blown.size(), vanilla.size());
			}
		} else if (CHECKED.get() % 24 == 0) {
			Afterburner.LOGGER.info("Explosion check: {} explosions, {} differed; block search {} us each, the game's way {} us", CHECKED.get(), WRONG.get(),
					OURS_NANOS.get() / 1000 / CHECKED.get(), VANILLA_NANOS.get() / 1000 / CHECKED.get());
		}
		return blown;
	}

	private static Set<BlockPos> cached(Explosion explosion, World world, double x, double y, double z, float size, Entity exploder, float[] chance) {
		Set<BlockPos> set = Sets.<BlockPos>newHashSet();
		Long2ObjectOpenHashMap<Spot> spots = new Long2ObjectOpenHashMap<>(2048);
		Random rand = world.rand;
		int ray = 0;
		for (int j = 0; j < 16; ++j) {
			for (int k = 0; k < 16; ++k) {
				for (int l = 0; l < 16; ++l) {
					if (j == 0 || j == 15 || k == 0 || k == 15 || l == 0 || l == 15) {
						double d0 = (double) ((float) j / 15.0F * 2.0F - 1.0F);
						double d1 = (double) ((float) k / 15.0F * 2.0F - 1.0F);
						double d2 = (double) ((float) l / 15.0F * 2.0F - 1.0F);
						double d3 = Math.sqrt(d0 * d0 + d1 * d1 + d2 * d2);
						d0 = d0 / d3;
						d1 = d1 / d3;
						d2 = d2 / d3;
						float f = size * (0.7F + (chance != null ? chance[ray++] : rand.nextFloat()) * 0.6F);
						double d4 = x;
						double d6 = y;
						double d8 = z;

						for (; f > 0.0F; f -= 0.22500001F) {
							int bx = MathHelper.floor(d4), by = MathHelper.floor(d6), bz = MathHelper.floor(d8);
							long key = ((long) bx & 0x3FFFFFFL) << 38 | ((long) by & 0xFFFL) << 26 | ((long) bz & 0x3FFFFFFL);
							Spot spot = spots.get(key);
							if (spot == null) {
								BlockPos pos = new BlockPos(bx, by, bz);
								IBlockState state = world.getBlockState(pos);
								if (state.getMaterial() != Material.AIR) {
									float resistance = exploder != null ? exploder.getExplosionResistance(explosion, world, pos, state)
											: state.getBlock().getExplosionResistance(world, pos, (Entity) null, explosion);
									spot = new Spot(pos, state, true, resistance);
								} else {
									spot = new Spot(pos, state, false, 0.0F);
								}
								spots.put(key, spot);
							}

							if (spot.resists) {
								f -= (spot.resistance + 0.3F) * 0.3F;
							}

							if (f > 0.0F && !spot.blown && (exploder == null || exploder.canExplosionDestroyBlock(explosion, world, spot.pos, spot.state, f))) {
								set.add(spot.pos);
								spot.blown = true;
							}

							d4 += d0 * 0.30000001192092896D;
							d6 += d1 * 0.30000001192092896D;
							d8 += d2 * 0.30000001192092896D;
						}
					}
				}
			}
		}
		return set;
	}

	private static Set<BlockPos> vanilla(Explosion explosion, World world, double x, double y, double z, float size, Entity exploder, float[] chance) {
		Set<BlockPos> set = Sets.<BlockPos>newHashSet();
		int ray = 0;
		for (int j = 0; j < 16; ++j) {
			for (int k = 0; k < 16; ++k) {
				for (int l = 0; l < 16; ++l) {
					if (j == 0 || j == 15 || k == 0 || k == 15 || l == 0 || l == 15) {
						double d0 = (double) ((float) j / 15.0F * 2.0F - 1.0F);
						double d1 = (double) ((float) k / 15.0F * 2.0F - 1.0F);
						double d2 = (double) ((float) l / 15.0F * 2.0F - 1.0F);
						double d3 = Math.sqrt(d0 * d0 + d1 * d1 + d2 * d2);
						d0 = d0 / d3;
						d1 = d1 / d3;
						d2 = d2 / d3;
						float f = size * (0.7F + chance[ray++] * 0.6F);
						double d4 = x;
						double d6 = y;
						double d8 = z;

						for (; f > 0.0F; f -= 0.22500001F) {
							BlockPos blockpos = new BlockPos(d4, d6, d8);
							IBlockState iblockstate = world.getBlockState(blockpos);

							if (iblockstate.getMaterial() != Material.AIR) {
								float f2 = exploder != null ? exploder.getExplosionResistance(explosion, world, blockpos, iblockstate) : iblockstate.getBlock().getExplosionResistance(world, blockpos, (Entity) null, explosion);
								f -= (f2 + 0.3F) * 0.3F;
							}

							if (f > 0.0F && (exploder == null || exploder.canExplosionDestroyBlock(explosion, world, blockpos, iblockstate, f))) {
								set.add(blockpos);
							}

							d4 += d0 * 0.30000001192092896D;
							d6 += d1 * 0.30000001192092896D;
							d8 += d2 * 0.30000001192092896D;
						}
					}
				}
			}
		}
		return set;
	}
}
