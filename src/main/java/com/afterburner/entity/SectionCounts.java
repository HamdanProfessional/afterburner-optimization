package com.afterburner.entity;

import java.lang.reflect.Method;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.util.ClassInheritanceMultiMap;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldServerMulti;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

public final class SectionCounts {
	public static final int INVENTORY = 1, ITEM = 2, COLLIDES = 4;

	private static final String COLLISION_BOX = methodName("func_70046_E", AxisAlignedBB.class);
	private static final String COLLISION_WITH = methodName("func_70114_g", AxisAlignedBB.class, Entity.class);
	private static final String PARTS = methodName("func_70021_al", Entity[].class);

	private static final ClassValue<Integer> KINDS = new ClassValue<Integer>() {
		@Override
		protected Integer computeValue(Class<?> type) {
			if (PARTS == null || declaredBelowEntity(type, PARTS)) return INVENTORY | ITEM | COLLIDES;
			int kinds = 0;
			if (IInventory.class.isAssignableFrom(type)) kinds |= INVENTORY;
			if (EntityItem.class.isAssignableFrom(type)) kinds |= ITEM;
			if (COLLISION_BOX == null || declaredBelowEntity(type, COLLISION_BOX)) kinds |= COLLIDES;
			return kinds;
		}
	};
	private static final ClassValue<Boolean> COLLIDES_WITH_OTHERS = new ClassValue<Boolean>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return COLLISION_WITH == null || declaredBelowEntity(type, COLLISION_WITH, Entity.class);
		}
	};

	private SectionCounts() {
	}

	public static int kinds(Class<?> type) {
		return KINDS.get(type);
	}

	public static boolean collidesWithOthers(Entity entity) {
		return COLLIDES_WITH_OTHERS.get(entity.getClass());
	}

	public static boolean plainWorld(World world) {
		return PLAIN_WORLD.get(world.getClass());
	}

	private static final ClassValue<Boolean> PLAIN_WORLD = new ClassValue<Boolean>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return type == WorldServer.class || type == WorldServerMulti.class || "net.minecraft.client.multiplayer.WorldClient".equals(type.getName());
		}
	};

	public static int count(World world, AxisAlignedBB box, int kind, int stopAt, boolean byClass) {
		double reach = World.MAX_ENTITY_RADIUS;
		int minX = MathHelper.floor((box.minX - reach) / 16.0D);
		int minZ = MathHelper.floor((box.minZ - reach) / 16.0D);
		int endX, endZ;
		if (byClass) {
			endX = MathHelper.ceil((box.maxX + reach) / 16.0D);
			endZ = MathHelper.ceil((box.maxZ + reach) / 16.0D);
		} else {
			endX = MathHelper.floor((box.maxX + reach) / 16.0D) + 1;
			endZ = MathHelper.floor((box.maxZ + reach) / 16.0D) + 1;
		}
		int count = 0;
		for (int x = minX; x < endX; x++) {
			for (int z = minZ; z < endZ; z++) {
				Chunk chunk = world.getChunkProvider().getLoadedChunk(x, z);
				if (chunk == null) continue;
				ClassInheritanceMultiMap<Entity>[] lists = chunk.getEntityLists();
				int low = MathHelper.clamp(MathHelper.floor((box.minY - reach) / 16.0D), 0, lists.length - 1);
				int high = MathHelper.clamp(MathHelper.floor((box.maxY + reach) / 16.0D), 0, lists.length - 1);
				for (int y = low; y <= high; y++) {
					count += ((EntityCounts) lists[y]).ab$count(kind);
					if (count >= stopAt) return count;
				}
			}
		}
		return count;
	}

	private static final String IS_WET = methodName("func_70026_G", boolean.class);
	private static final String IS_BURNING = methodName("func_70027_ad", boolean.class);
	private static final ClassValue<Boolean> PLAIN_WET_CHECKS = new ClassValue<Boolean>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return IS_WET != null && IS_BURNING != null && !declaredBelowEntity(type, IS_WET) && !declaredBelowEntity(type, IS_BURNING);
		}
	};

	public static boolean plainWetChecks(Class<?> type) {
		return PLAIN_WET_CHECKS.get(type);
	}

	public static boolean declaredBelowEntity(Class<?> type, String name, Class<?>... parameters) {
		for (Class<?> c = type; c != null && c != Entity.class; c = c.getSuperclass()) {
			try {
				c.getDeclaredMethod(name, parameters);
				return true;
			} catch (NoSuchMethodException e) {
			} catch (LinkageError e) {
				return true;
			}
		}
		return false;
	}

	public static String methodName(String srg, Class<?> returns, Class<?>... parameters) {
		try {
			Method m = ObfuscationReflectionHelper.findMethod(Entity.class, srg, returns, parameters);
			return m.getName();
		} catch (RuntimeException e) {
			return null;
		}
	}
}
