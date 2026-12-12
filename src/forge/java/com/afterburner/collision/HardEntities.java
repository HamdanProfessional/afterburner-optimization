package com.afterburner.collision;

import net.minecraft.world.entity.Entity;

import org.jspecify.annotations.Nullable;

public final class HardEntities {
	private static final ClassValue<Boolean> HARD = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return declaredIn(type, "canBeCollidedWith", 0) != Entity.class;
		}
	};
	private static final ClassValue<Boolean> PLAIN = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return declaredIn(type, "canCollideWith", 1) == Entity.class;
		}
	};

	private HardEntities() {
	}

	public static boolean isHard(Entity entity) {
		return HARD.get(entity.getClass());
	}

	public static boolean bumpsOnlyIntoHard(Entity entity) {
		return PLAIN.get(entity.getClass());
	}

	private static @Nullable Class<?> declaredIn(Class<?> type, String name, int params) {
		Class<?>[] parameters = params == 0 ? new Class<?>[0] : new Class<?>[] {Entity.class};
		try {
			for (Class<?> c = type; c != null && c != Entity.class; c = c.getSuperclass()) {
				try {
					c.getDeclaredMethod(name, parameters);
					return c;
				} catch (NoSuchMethodException e) {
				}
			}
			return Entity.class;
		} catch (LinkageError e) {
			return null;
		}
	}
}
