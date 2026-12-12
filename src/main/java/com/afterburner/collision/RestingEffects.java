package com.afterburner.collision;

import com.afterburner.mixin.collision.MovementAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.List;

public final class RestingEffects {
	private static final int MAX_MOVEMENTS = 4;

	public interface Holder {
		Cache afterburner$effectCache();
	}

	public static final class Cache {
		private boolean valid;
		private boolean inert;
		private int movements;
		private final double[] path = new double[MAX_MOVEMENTS * 6];
		private boolean onGround;
		private SectionRegion.Snapshot region;
		public Object[] before;
	}

	private static final ClassValue<Boolean> INERT = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			for (Class<?> c = type; c != null && c != Block.class && c != BlockBehaviour.class && c != Object.class; c = c.getSuperclass()) {
				for (Method m : c.getDeclaredMethods()) {
					if (overridesEffect(m)) return false;
				}
			}
			return true;
		}
	};

	private static final ThreadLocal<double[]> SCRATCH = ThreadLocal.withInitial(() -> new double[MAX_MOVEMENTS * 6]);

	private RestingEffects() {
	}

	private static boolean overridesEffect(Method m) {
		Class<?>[] p = m.getParameterTypes();
		if (m.getReturnType() != void.class || p.length != 4) return false;
		boolean stepOn = p[0] == Level.class && p[1] == BlockPos.class && p[2] == BlockState.class && p[3] == Entity.class;
		boolean inside = p[0] == BlockState.class && p[1] == Level.class && p[2] == BlockPos.class && p[3] == Entity.class;
		return stepOn || inside;
	}

	public static boolean wouldDoNothing(Entity item, List<?> recorded, Vec3 lastFrom, Vec3 lastTo, boolean affectedByBlocks, int fireImmuneTicks, boolean wasOnFire) {
		if (!affectedByBlocks || wasOnFire || !(item.level() instanceof ServerLevel level)) return false;
		int k = recorded.size();
		int n = k + 1;
		if (n > MAX_MOVEMENTS) return false;
		double[] path = SCRATCH.get();
		for (int i = 0; i < k; i++) {
			MovementAccessor m = (MovementAccessor) recorded.get(i);
			put(path, i, m.afterburner$from(), m.afterburner$to());
		}
		put(path, k, lastFrom, lastTo);
		if (!(item instanceof ItemEntity)) {
			if (!(item instanceof Mob) || item.isPassenger() || item.isVehicle()) return false;
			for (int i = 0; i < n; i++) {
				if (path[i * 6] != path[i * 6 + 3] || path[i * 6 + 1] != path[i * 6 + 4] || path[i * 6 + 2] != path[i * 6 + 5]) return false;
			}
		}
		if (item.isOnFire() || item.isFreezing() || item.getRemainingFireTicks() != -fireImmuneTicks) return false;
		if (fireImmuneTicks != 0) return false;
		Cache known = ((Holder) item).afterburner$effectCache();
		if (known.valid && known.movements == n && known.onGround == item.onGround() && same(known.path, path, n) && known.region.stillValid()) return known.inert;
		double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			int o = i * 6;
			minX = Math.min(minX, Math.min(path[o], path[o + 3])); maxX = Math.max(maxX, Math.max(path[o], path[o + 3]));
			minY = Math.min(minY, Math.min(path[o + 1], path[o + 4])); maxY = Math.max(maxY, Math.max(path[o + 1], path[o + 4]));
			minZ = Math.min(minZ, Math.min(path[o + 2], path[o + 5])); maxZ = Math.max(maxZ, Math.max(path[o + 2], path[o + 5]));
		}
		int x0 = Mth.floor(minX - 1.0), x1 = Mth.floor(maxX + 1.0), y0 = Mth.floor(minY - 1.0), y1 = Mth.floor(maxY + 1.0);
		int z0 = Mth.floor(minZ - 1.0), z1 = Mth.floor(maxZ + 1.0);
		SectionRegion region = SectionRegion.of(level, x0, y0, z0, x1, y1, z1);
		if (region == null) return false;
		Cache cache = known;
		boolean inert = true;
		for (int y = y0; y <= y1 && inert; y++) {
			for (int x = x0; x <= x1 && inert; x++) {
				for (int z = z0; z <= z1; z++) {
					BlockState state = region.state(x, y, z);
					if (!state.isAir() && !INERT.get(state.getBlock().getClass())) {
						inert = false;
						break;
					}
				}
			}
		}
		cache.valid = !region.hasShulkerBox();
		cache.inert = inert;
		cache.movements = n;
		cache.onGround = item.onGround();
		System.arraycopy(path, 0, cache.path, 0, n * 6);
		cache.region = region.snapshot();
		return inert;
	}

	private static void put(double[] path, int i, Vec3 from, Vec3 to) {
		int o = i * 6;
		path[o] = from.x; path[o + 1] = from.y; path[o + 2] = from.z;
		path[o + 3] = to.x; path[o + 4] = to.y; path[o + 5] = to.z;
	}

	private static boolean same(double[] stored, double[] path, int n) {
		for (int i = 0, end = n * 6; i < end; i++) {
			if (stored[i] != path[i]) return false;
		}
		return true;
	}

	public static Object[] snapshot(Entity item) {
		AABB box = item.getBoundingBox();
		return new Object[]{item.getRemainingFireTicks(), item.getTicksFrozen(), item.position(), item.getDeltaMovement(), box, item.onGround(), item.isOnFire(),
				item instanceof LivingEntity living ? living.getHealth() : 0.0F};
	}

	public static boolean sameSnapshot(Object[] a, Object[] b) {
		return java.util.Arrays.equals(a, b);
	}
}
