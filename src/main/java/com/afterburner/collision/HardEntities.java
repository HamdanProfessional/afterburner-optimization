package com.afterburner.collision;

import com.afterburner.MethodNames;
import net.minecraft.world.entity.Entity;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;

public final class HardEntities {
	private static final String CAN_BE_COLLIDED_WITH = MethodNames.of((MethodNames.Of1<Entity, Entity>) Entity::canBeCollidedWith);
	private static final String CAN_COLLIDE_WITH = MethodNames.of((MethodNames.Of1<Entity, Entity>) Entity::canCollideWith);

	private static final ClassValue<Boolean> HARD = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return declaredIn(type, CAN_BE_COLLIDED_WITH, 1) != Entity.class;
		}
	};
	private static final ClassValue<Boolean> PLAIN = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return declaredIn(type, CAN_COLLIDE_WITH, 1) == Entity.class;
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
		try {
			for (Class<?> c = type; c != null && c != Entity.class; c = c.getSuperclass()) {
				for (Method method : c.getDeclaredMethods()) {
					if (method.getName().equals(name) && method.getParameterCount() == params
							&& (params == 0 || method.getParameterTypes()[0] == Entity.class)) {
						return c;
					}
				}
			}
			return Entity.class;
		} catch (LinkageError e) {
			return null;
		}
	}
}
