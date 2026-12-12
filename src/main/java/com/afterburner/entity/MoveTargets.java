package com.afterburner.entity;

import com.afterburner.world.SectionKinds;
import net.minecraft.entity.ai.EntityAIHarvestFarmland;
import net.minecraft.entity.ai.EntityAIMoveToBlock;
import net.minecraft.entity.ai.EntityAIOcelotSit;
import net.minecraft.entity.passive.EntityRabbit;

public final class MoveTargets {
	private static final Class<?> RABBIT_RAID = rabbitRaid();

	private static final ClassValue<Integer> KIND = new ClassValue<Integer>() {
		@Override
		protected Integer computeValue(Class<?> type) {
			if (type == EntityAIHarvestFarmland.class || (RABBIT_RAID != null && type == RABBIT_RAID)) return SectionKinds.FARM;
			if (type == EntityAIOcelotSit.class) return SectionKinds.SEAT;
			return 0;
		}
	};

	private MoveTargets() {
	}

	public static int kind(Class<?> goal) {
		return KIND.get(goal);
	}

	private static Class<?> rabbitRaid() {
		try {
			Class<?> found = null;
			for (Class<?> c : EntityRabbit.class.getDeclaredClasses()) {
				if (EntityAIMoveToBlock.class.isAssignableFrom(c)) {
					if (found != null) return null;
					found = c;
				}
			}
			return found;
		} catch (RuntimeException | LinkageError e) {
			return null;
		}
	}
}
