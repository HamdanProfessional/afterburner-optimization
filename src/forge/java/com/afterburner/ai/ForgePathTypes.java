package com.afterburner.ai;

import com.afterburner.Afterburner;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class ForgePathTypes {
	private static final Map<Class<?>, Boolean> OWN = new ConcurrentHashMap<>();
	private static volatile boolean warned;

	private ForgePathTypes() {
	}

	static boolean hasOwn(Object block) {
		return OWN.computeIfAbsent(block.getClass(), ForgePathTypes::overrides);
	}

	private static boolean overrides(Class<?> type) {
		try {
			for (Class<?> c = type; c != null && c != Block.class; c = c.getSuperclass()) {
				if (declares(c, "getBlockPathType", BlockState.class, BlockGetter.class, BlockPos.class, Mob.class)
						|| declares(c, "getAdjacentBlockPathType", BlockState.class, BlockGetter.class, BlockPos.class, Mob.class, PathType.class)
						|| declares(c, "isBurning", BlockState.class, BlockGetter.class, BlockPos.class)) {
					return true;
				}
			}
			return false;
		} catch (LinkageError e) {
			if (!warned) {
				warned = true;
				Afterburner.LOGGER.warn("Afterburner can't tell whether {} has its own path type, so it counts as one: {}", type.getName(), e.toString());
			}
			return true;
		}
	}

	private static boolean declares(Class<?> type, String name, Class<?>... parameters) {
		try {
			type.getDeclaredMethod(name, parameters);
			return true;
		} catch (NoSuchMethodException e) {
			return false;
		}
	}
}
