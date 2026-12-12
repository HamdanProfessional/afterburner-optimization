package com.afterburner.world;

import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.world.World;

public final class SpawnCensus {
	private static final EnumCreatureType[] TYPES = EnumCreatureType.values();
	private static final int ASK = -1;
	private static final ClassValue<Integer> KINDS = new ClassValue<Integer>() {
		@Override
		protected Integer computeValue(Class<?> type) {
			for (Class<?> c = type; c != null && c != Entity.class; c = c.getSuperclass()) {
				try {
					c.getDeclaredMethod("isCreatureType", EnumCreatureType.class, boolean.class);
					return ASK;
				} catch (NoSuchMethodException e) {
				} catch (LinkageError e) {
					return ASK;
				}
			}
			int kinds = 0;
			for (int i = 0; i < TYPES.length; i++) {
				if (TYPES[i].getCreatureClass().isAssignableFrom(type)) kinds |= 1 << i;
			}
			return kinds;
		}
	};

	private static World round;
	private static int[] counts;
	private static int seen;
	private static Object last;

	private SpawnCensus() {
	}

	public static void begin(World world) {
		round = TYPES.length <= 31 && EnumCreatureType.values().length == TYPES.length ? world : null;
		counts = null;
		last = null;
	}

	public static void end() {
		round = null;
		counts = null;
		last = null;
	}

	public static int count(World world, EnumCreatureType type) {
		if (round != world) return -1;
		List<Entity> list = world.loadedEntityList;
		int size = list.size();
		if (counts == null || size < seen || seen > 0 && list.get(seen - 1) != last) {
			counts = new int[TYPES.length];
			seen = 0;
		}
		for (int i = seen; i < size; i++) add(list.get(i));
		seen = size;
		last = size > 0 ? list.get(size - 1) : null;
		return counts[type.ordinal()];
	}

	public static int gameCount(World world, EnumCreatureType type) {
		int count = 0;
		for (Entity entity : world.loadedEntityList) {
			if (entity.isCreatureType(type, true)) count++;
		}
		return count;
	}

	private static void add(Entity entity) {
		int kinds = KINDS.get(entity.getClass());
		if (kinds == ASK) {
			for (int i = 0; i < TYPES.length; i++) {
				if (entity.isCreatureType(TYPES[i], true)) counts[i]++;
			}
			return;
		}
		if (kinds == 0) return;
		if (entity instanceof EntityLiving && ((EntityLiving) entity).isNoDespawnRequired()) return;
		for (int i = 0; kinds != 0; i++, kinds >>>= 1) {
			if ((kinds & 1) != 0) counts[i]++;
		}
	}
}
