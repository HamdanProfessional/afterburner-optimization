package com.afterburner.client.render;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.atomic.LongAdder;

public final class LeafCulling {
	private static final LongAdder LEFT_OUT = new LongAdder();

	private LeafCulling() {
	}

	public static boolean render(BlockGetter level, BlockState state, BlockState neighbor, BlockPos beyond) {
		if (!(state.getBlock() instanceof LeavesBlock) || !(neighbor.getBlock() instanceof LeavesBlock)) return true;
		BlockState past = level.getBlockState(beyond);
		if (past.getBlock() instanceof LeavesBlock || past.isSolidRender(level, beyond)) {
			LEFT_OUT.increment();
			return false;
		}
		return true;
	}

	public static void reset() {
		LEFT_OUT.reset();
	}

	public static String summary() {
		return "Leaf culling: " + String.format("%,d", LEFT_OUT.sum()) + " leaf faces left out";
	}
}
