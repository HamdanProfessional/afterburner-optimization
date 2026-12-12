package com.afterburner.entity;

import com.afterburner.Afterburner;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.scores.PlayerTeam;

import java.util.Collection;
import java.util.function.Predicate;
import java.util.concurrent.atomic.AtomicLong;

public final class EpChecks {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkEntityChecks");
	private static final AtomicLong CLIMB = new AtomicLong(), CLIMB_WRONG = new AtomicLong();
	private static final AtomicLong WALL = new AtomicLong(), WALL_WRONG = new AtomicLong(), WALL_TRUE = new AtomicLong();
	private static final AtomicLong PUSH = new AtomicLong(), PUSH_WRONG = new AtomicLong(), PUSH_TRUE = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			Afterburner.LOGGER.info(summary());
			System.out.println(summary());
		}, "afterburner-entity-checks"));
	}

	public interface ClimbState {
		int afterburner$climb();

		void afterburner$setClimb(int value);
	}

	private static volatile int epoch = 1;

	private EpChecks() {
	}

	public static synchronized void tagsChanged() {
		epoch++;
	}

	public static boolean climbable(BlockState state) {
		ClimbState s = (ClimbState) state;
		int e = epoch;
		int value = s.afterburner$climb();
		boolean answer;
		if (value >>> 1 == e) {
			answer = (value & 1) != 0;
		} else {
			answer = state.is(BlockTags.CLIMBABLE);
			s.afterburner$setClimb(e << 1 | (answer ? 1 : 0));
			return answer;
		}
		if (CHECK) {
			boolean vanilla = state.is(BlockTags.CLIMBABLE);
			periodic(CLIMB.incrementAndGet());
			if (vanilla != answer && CLIMB_WRONG.incrementAndGet() <= 20) Afterburner.LOGGER.error("Entity check failed (climbable): {} kept {}, tag says {}", state, answer, vanilla);
		}
		return answer;
	}

	public static boolean inWall(Entity entity, EntityDimensions dimensions) {
		float checkWidth = dimensions.width() * 0.8F;
		AABB eyeBb = AABB.ofSize(entity.getEyePosition(), checkWidth, 1.0E-6, checkWidth);
		Level level = entity.level();
		int x0 = Mth.floor(eyeBb.minX), x1 = Mth.floor(eyeBb.maxX);
		int y0 = Mth.floor(eyeBb.minY), y1 = Mth.floor(eyeBb.maxY);
		int z0 = Mth.floor(eyeBb.minZ), z1 = Mth.floor(eyeBb.maxZ);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		VoxelShape eyeShape = null;
		for (int z = z0; z <= z1; z++) {
			for (int y = y0; y <= y1; y++) {
				for (int x = x0; x <= x1; x++) {
					pos.set(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (!state.isAir() && state.isSuffocating(level, pos)) {
						if (eyeShape == null) eyeShape = Shapes.create(eyeBb);
						if (Shapes.joinIsNotEmpty(state.getCollisionShape(level, pos).move(pos.getX(), pos.getY(), pos.getZ()), eyeShape, BooleanOp.AND)) return true;
					}
				}
			}
		}
		return false;
	}

	private static void periodic(long n) {
		if (n % 500_000 == 0) Afterburner.LOGGER.info(summary());
	}

	public static void wallResult(boolean mine, boolean vanilla, Entity entity) {
		periodic(WALL.incrementAndGet());
		if (vanilla) WALL_TRUE.incrementAndGet();
		if (mine != vanilla && WALL_WRONG.incrementAndGet() <= 20) Afterburner.LOGGER.error("Entity check failed (in wall): {} at {} gave {}, vanilla {}", entity, entity.position(), mine, vanilla);
	}

	public static final class Pushable implements Predicate<Entity> {
		private final Predicate<Entity> vanilla;
		private final Collection<PlayerTeam> teams;

		public Pushable(Predicate<Entity> vanilla, Collection<PlayerTeam> teams) {
			this.vanilla = vanilla;
			this.teams = teams;
		}

		@Override
		public boolean test(Entity input) {
			if (!teams.isEmpty()) return vanilla.test(input);
			boolean mine = !input.isSpectator() && input.isPushable();
			if (CHECK) {
				boolean expected = vanilla.test(input);
				periodic(PUSH.incrementAndGet());
				if (expected) PUSH_TRUE.incrementAndGet();
				if (expected != mine && PUSH_WRONG.incrementAndGet() <= 20) Afterburner.LOGGER.error("Entity check failed (pushable): {} gave {}, vanilla {}", input, mine, expected);
			}
			return mine;
		}
	}

	public static final AtomicLong FLUID_SECTIONS = new AtomicLong(), FLUID_SKIPPED = new AtomicLong();
	public static final AtomicLong EFFECTS_EXACT = new AtomicLong(), EFFECTS_CONTAINED = new AtomicLong(), EFFECTS_WORKED_OUT = new AtomicLong();

	public static String summary() {
		return "fluid memo: " + String.format("%,d", FLUID_SECTIONS.get()) + " checks in fluid sections, " + String.format("%,d", FLUID_SKIPPED.get())
				+ " answered from the memo; block effects: " + String.format("%,d", EFFECTS_EXACT.get()) + " same path, " + String.format("%,d", EFFECTS_CONTAINED.get())
				+ " inside the kept range, " + String.format("%,d", EFFECTS_WORKED_OUT.get()) + " worked out; entity checks: climbable " + String.format("%,d", CLIMB.get()) + " compared, " + CLIMB_WRONG.get() + " different; in wall "
				+ String.format("%,d", WALL.get()) + " compared (" + String.format("%,d", WALL_TRUE.get()) + " true), " + WALL_WRONG.get() + " different; pushable "
				+ String.format("%,d", PUSH.get()) + " compared (" + String.format("%,d", PUSH_TRUE.get()) + " true), " + PUSH_WRONG.get() + " different";
	}
}
