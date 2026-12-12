package com.afterburner.explosion;

import com.afterburner.Afterburner;
import com.afterburner.MethodNames;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicLong;

public final class ExposureRays {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkExposure");
	private static final AtomicLong SAMPLES = new AtomicLong();
	private static final AtomicLong WRONG_SAMPLES = new AtomicLong();
	private static final AtomicLong ENTITIES = new AtomicLong();
	private static final AtomicLong WRONG_ENTITIES = new AtomicLong();
	private static long nextReport = 100_000;

	private static @Nullable Scope scope;

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(summary()), "afterburner-exposure-check"));
	}

	private ExposureRays() {
	}

	private interface ShapeMethod extends java.io.Serializable {
		VoxelShape shape(BlockBehaviour self, BlockState state, BlockGetter level, BlockPos pos, CollisionContext context);
	}

	private static final String COLLISION_SHAPE = MethodNames.of((ShapeMethod) BlockBehaviour::getCollisionShape);

	private static final ClassValue<Boolean> PLAIN_COLLISION = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			for (Class<?> k = type; k != null; k = k.getSuperclass()) {
				try {
					k.getDeclaredMethod(COLLISION_SHAPE, BlockState.class, BlockGetter.class, BlockPos.class, CollisionContext.class);
					return k == BlockBehaviour.class;
				} catch (NoSuchMethodException ignored) {
				}
			}
			return false;
		}
	};

	public static final class Scope {
		final @Nullable Scope outer;
		final Level level;
		final Long2ObjectOpenHashMap<VoxelShape> shapes = new Long2ObjectOpenHashMap<>(1024);

		Scope(@Nullable Scope outer, Level level) {
			this.outer = outer;
			this.level = level;
		}
	}

	public static @Nullable Scope enter(Level level) {
		Scope entered = new Scope(scope, level);
		scope = entered;
		return entered;
	}

	public static void leave(@Nullable Scope entered) {
		if (entered != null) scope = entered.outer;
	}

	public static void changed() {
		for (Scope s = scope; s != null; s = s.outer) s.shapes.clear();
	}

	public static float seenPercent(Vec3 center, Entity entity) {
		AABB bb = entity.getBoundingBox();
		double xs = 1.0 / ((bb.maxX - bb.minX) * 2.0 + 1.0);
		double ys = 1.0 / ((bb.maxY - bb.minY) * 2.0 + 1.0);
		double zs = 1.0 / ((bb.maxZ - bb.minZ) * 2.0 + 1.0);
		double xOffset = (1.0 - Math.floor(1.0 / xs) * xs) / 2.0;
		double zOffset = (1.0 - Math.floor(1.0 / zs) * zs) / 2.0;
		if (!(xs < 0.0) && !(ys < 0.0) && !(zs < 0.0)) {
			Level level = entity.level();
			Scope s = scope;
			Long2ObjectOpenHashMap<VoxelShape> shared = s != null && s.level == level ? s.shapes : null;
			Long2ObjectOpenHashMap<VoxelShape> own = new Long2ObjectOpenHashMap<>(64);
			CollisionContext context = CollisionContext.of(entity);
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			int hits = 0;
			int count = 0;

			for (double xx = 0.0; xx <= 1.0; xx += xs) {
				for (double yy = 0.0; yy <= 1.0; yy += ys) {
					for (double zz = 0.0; zz <= 1.0; zz += zs) {
						double x = Mth.lerp(xx, bb.minX, bb.maxX);
						double y = Mth.lerp(yy, bb.minY, bb.maxY);
						double z = Mth.lerp(zz, bb.minZ, bb.maxZ);
						Vec3 from = new Vec3(x + xOffset, y, z + zOffset);
						boolean missed = !blocked(level, from, center, context, shared, own, pos);
						if (CHECK) {
							boolean vanilla = level.clip(new ClipContext(from, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity)).getType()
									== HitResult.Type.MISS;
							sample(vanilla == missed, from, center, entity);
						}
						if (missed) {
							hits++;
						}

						count++;
					}
				}
			}

			return (float) hits / count;
		} else {
			return 0.0F;
		}
	}

	private static boolean blocked(Level level, Vec3 from, Vec3 to, CollisionContext context, @Nullable Long2ObjectOpenHashMap<VoxelShape> shared,
			Long2ObjectOpenHashMap<VoxelShape> own, BlockPos.MutableBlockPos pos) {
		if (from.equals(to)) {
			return false;
		}

		double toX = Mth.lerp(-1.0E-7, to.x, from.x);
		double toY = Mth.lerp(-1.0E-7, to.y, from.y);
		double toZ = Mth.lerp(-1.0E-7, to.z, from.z);
		double fromX = Mth.lerp(-1.0E-7, from.x, to.x);
		double fromY = Mth.lerp(-1.0E-7, from.y, to.y);
		double fromZ = Mth.lerp(-1.0E-7, from.z, to.z);
		int bx = Mth.floor(fromX);
		int by = Mth.floor(fromY);
		int bz = Mth.floor(fromZ);
		if (hits(level, bx, by, bz, from, to, context, shared, own, pos)) {
			return true;
		}

		double dx = toX - fromX;
		double dy = toY - fromY;
		double dz = toZ - fromZ;
		int signX = Mth.sign(dx);
		int signY = Mth.sign(dy);
		int signZ = Mth.sign(dz);
		double tDeltaX = signX == 0 ? Double.MAX_VALUE : signX / dx;
		double tDeltaY = signY == 0 ? Double.MAX_VALUE : signY / dy;
		double tDeltaZ = signZ == 0 ? Double.MAX_VALUE : signZ / dz;
		double tX = tDeltaX * (signX > 0 ? 1.0 - Mth.frac(fromX) : Mth.frac(fromX));
		double tY = tDeltaY * (signY > 0 ? 1.0 - Mth.frac(fromY) : Mth.frac(fromY));
		double tZ = tDeltaZ * (signZ > 0 ? 1.0 - Mth.frac(fromZ) : Mth.frac(fromZ));

		while (tX <= 1.0 || tY <= 1.0 || tZ <= 1.0) {
			if (tX < tY) {
				if (tX < tZ) {
					bx += signX;
					tX += tDeltaX;
				} else {
					bz += signZ;
					tZ += tDeltaZ;
				}
			} else if (tY < tZ) {
				by += signY;
				tY += tDeltaY;
			} else {
				bz += signZ;
				tZ += tDeltaZ;
			}

			if (hits(level, bx, by, bz, from, to, context, shared, own, pos)) {
				return true;
			}
		}

		return false;
	}

	private static boolean hits(Level level, int x, int y, int z, Vec3 from, Vec3 to, CollisionContext context,
			@Nullable Long2ObjectOpenHashMap<VoxelShape> shared, Long2ObjectOpenHashMap<VoxelShape> own, BlockPos.MutableBlockPos pos) {
		long key = BlockPos.asLong(x, y, z);
		VoxelShape shape = shared != null ? shared.get(key) : null;
		if (shape == null) shape = own.get(key);
		pos.set(x, y, z);
		if (shape == null) {
			BlockState state = level.getBlockState(pos);
			shape = state.getCollisionShape(level, pos, context);
			if (shared != null && PLAIN_COLLISION.get(state.getBlock().getClass())) shared.put(key, shape);
			else own.put(key, shape);
		}
		return !shape.isEmpty() && shape.clip(from, to, pos) != null;
	}

	private static void sample(boolean same, Vec3 from, Vec3 to, Entity entity) {
		long n = SAMPLES.incrementAndGet();
		if (!same && WRONG_SAMPLES.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Exposure check failed: ray from {} to {} for {} differs from Level.clip", from, to, entity);
		}
		if (n >= nextReport) {
			nextReport = n + 100_000;
			Afterburner.LOGGER.info(summary());
		}
	}

	public static void entity(float ours, float vanilla, Entity entity) {
		ENTITIES.incrementAndGet();
		if (Float.floatToRawIntBits(ours) != Float.floatToRawIntBits(vanilla) && WRONG_ENTITIES.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Exposure check failed: {} sees {} (vanilla {})", entity, ours, vanilla);
		}
	}

	public static String summary() {
		return "Exposure check: " + String.format("%,d", SAMPLES.get()) + " rays compared, " + WRONG_SAMPLES.get() + " different; "
				+ String.format("%,d", ENTITIES.get()) + " entities compared (float bits), " + WRONG_ENTITIES.get() + " different";
	}
}
