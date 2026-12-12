package com.afterburner.collision;

import com.afterburner.Features;
import com.afterburner.entity.EpChecks;
import com.afterburner.mixin.collision.MovementAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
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
	private static final boolean FLUID_IS_INERT = Boolean.getBoolean("afterburner.fluidIsInert");
	private static final boolean OLD_MARGIN = Boolean.getBoolean("afterburner.oldEffectsMargin");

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
		private int rx0, rx1, ry0, ry1, rz0, rz1;
		private double hw, hh;
		public int branch;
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

	private RestingEffects() {
	}

	private static boolean overridesEffect(Method m) {
		Class<?>[] p = m.getParameterTypes();
		if (m.getReturnType() != void.class) return false;
		boolean stepOn = p.length == 4 && p[0] == Level.class && p[1] == BlockPos.class && p[2] == BlockState.class && p[3] == Entity.class;
		boolean inside = p.length == 6 && p[0] == BlockState.class && p[1] == Level.class && p[2] == BlockPos.class && p[3] == Entity.class
				&& p[4] == InsideBlockEffectApplier.class && p[5] == boolean.class;
		return stepOn || inside;
	}

	public static boolean wouldDoNothing(Entity item, List<?> movements, boolean affectedByBlocks, int fireImmuneTicks) {
		if (!affectedByBlocks || !(item.level() instanceof ServerLevel level)) return false;
		boolean walking = Features.MOVING_INERT.enabled();
		if (!(item instanceof ItemEntity)) {
			if (!(item instanceof Mob) || item.isPassenger() || item.isVehicle()) return false;
			if (!walking) {
				for (int i = 0, k = movements.size(); i < k; i++) {
					MovementAccessor m = (MovementAccessor) movements.get(i);
					if (!m.afterburner$from().equals(m.afterburner$to())) return false;
				}
			}
		}
		if (item.isOnFire() || item.isFreezing() || item.getRemainingFireTicks() != -fireImmuneTicks) return false;
		int n = movements.size();
		if (n == 0 || n > MAX_MOVEMENTS) return false;
		Cache known = ((Holder) item).afterburner$effectCache();
		AABB size = item.getBoundingBox();
		double hw = OLD_MARGIN ? 0.0 : Math.max(size.getXsize(), size.getZsize()) * 0.5, hh = OLD_MARGIN ? 0.0 : size.getYsize();
		if (known.valid && known.movements == n && known.onGround == item.onGround() && hw <= known.hw && hh <= known.hh && same(known.path, movements) && known.region.stillValid()) {
			if (EpChecks.CHECK) EpChecks.EFFECTS_EXACT.incrementAndGet();
			known.branch = 1;
			return known.inert;
		}
		boolean contained = walking && known.valid && known.inert && known.onGround == item.onGround() && hw <= known.hw && hh <= known.hh;
		double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			MovementAccessor m = (MovementAccessor) movements.get(i);
			Vec3 from = m.afterburner$from(), to = m.afterburner$to();
			minX = Math.min(minX, Math.min(from.x, to.x)); maxX = Math.max(maxX, Math.max(from.x, to.x));
			minY = Math.min(minY, Math.min(from.y, to.y)); maxY = Math.max(maxY, Math.max(from.y, to.y));
			minZ = Math.min(minZ, Math.min(from.z, to.z)); maxZ = Math.max(maxZ, Math.max(from.z, to.z));
		}
		int x0 = Mth.floor(minX - hw - 1.0), x1 = Mth.floor(maxX + hw + 1.0), y0 = Mth.floor(minY - 1.0), y1 = Mth.floor(maxY + hh + 1.0);
		int z0 = Mth.floor(minZ - hw - 1.0), z1 = Mth.floor(maxZ + hw + 1.0);
		if (contained && x0 >= known.rx0 && x1 <= known.rx1 && y0 >= known.ry0 && y1 <= known.ry1 && z0 >= known.rz0 && z1 <= known.rz1 && known.region.stillValid()) {
			if (EpChecks.CHECK) EpChecks.EFFECTS_CONTAINED.incrementAndGet();
			known.branch = 2;
			return true;
		}
		if (EpChecks.CHECK) EpChecks.EFFECTS_WORKED_OUT.incrementAndGet();
		SectionRegion region = SectionRegion.of(level, x0, y0, z0, x1, y1, z1);
		if (region == null) {
			known.valid = false;
			return false;
		}
		Cache cache = known;
		boolean inert = true;
		for (int y = y0; y <= y1 && inert; y++) {
			for (int x = x0; x <= x1 && inert; x++) {
				for (int z = z0; z <= z1; z++) {
					BlockState state = region.state(x, y, z);
					if (!state.isAir() && (!INERT.get(state.getBlock().getClass()) || !FLUID_IS_INERT && !state.getFluidState().isEmpty())) {
						inert = false;
						break;
					}
				}
			}
		}
		cache.valid = !region.hasShulkerBox() && !region.hasMovingPiston();
		cache.inert = inert;
		cache.movements = n;
		cache.onGround = item.onGround();
		for (int i = 0; i < n; i++) {
			MovementAccessor m = (MovementAccessor) movements.get(i);
			Vec3 from = m.afterburner$from(), to = m.afterburner$to();
			cache.path[i * 6] = from.x; cache.path[i * 6 + 1] = from.y; cache.path[i * 6 + 2] = from.z;
			cache.path[i * 6 + 3] = to.x; cache.path[i * 6 + 4] = to.y; cache.path[i * 6 + 5] = to.z;
		}
		cache.region = region.snapshot();
		cache.rx0 = x0; cache.rx1 = x1; cache.ry0 = y0; cache.ry1 = y1; cache.rz0 = z0; cache.rz1 = z1;
		cache.hw = hw;
		cache.hh = hh;
		cache.branch = 3;
		return inert;
	}

	private static boolean same(double[] stored, List<?> movements) {
		for (int i = 0, n = movements.size(); i < n; i++) {
			MovementAccessor m = (MovementAccessor) movements.get(i);
			Vec3 from = m.afterburner$from(), to = m.afterburner$to();
			if (stored[i * 6] != from.x || stored[i * 6 + 1] != from.y || stored[i * 6 + 2] != from.z
					|| stored[i * 6 + 3] != to.x || stored[i * 6 + 4] != to.y || stored[i * 6 + 5] != to.z) return false;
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
