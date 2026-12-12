package com.afterburner.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;

import java.lang.reflect.Method;

public final class RwNeighborPos {
	private static final ClassValue<Boolean> NOOP = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			for (Class<?> c = type; c != null && c != BlockBehaviour.class; c = c.getSuperclass()) {
				for (Method m : c.getDeclaredMethods()) {
					if (m.getName().equals("neighborChanged") && m.getParameterCount() == 6) {
						Class<?>[] p = m.getParameterTypes();
						if (p[0] == BlockState.class && p[1] == Level.class && p[2] == BlockPos.class && p[3] == Block.class && p[4] == Orientation.class) return false;
					}
				}
			}
			return type.getName().startsWith("net.minecraft.");
		}
	};

	public static final boolean COUNT = Boolean.getBoolean("afterburner.rwCount");
	public static long shared, allocated;

	private RwNeighborPos() {
	}

	public static String summary() {
		return String.format("Neighbour updates: %,d with the shared position, %,d with a new one", shared, allocated);
	}

	public static boolean ignoresNeighbor(Block block) {
		return NOOP.get(block.getClass());
	}
}
