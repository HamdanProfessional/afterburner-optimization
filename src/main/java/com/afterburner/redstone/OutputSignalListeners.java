package com.afterburner.redstone;

import java.lang.reflect.Method;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class OutputSignalListeners {
	private static final ClassValue<Boolean> LISTENS = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			for (Class<?> c = type; c != null && c != Block.class && c != Object.class; c = c.getSuperclass()) {
				try {
					for (Method m : c.getDeclaredMethods()) {
						String name = m.getName();
						if (name.equals("onNeighborChange") || name.equals("getWeakChanges")) return Boolean.TRUE;
					}
				} catch (Throwable t) {
					return Boolean.TRUE;
				}
			}
			return Boolean.FALSE;
		}
	};

	private OutputSignalListeners() {
	}

	public static boolean listens(BlockState state) {
		return LISTENS.get(state.getBlock().getClass());
	}
}
