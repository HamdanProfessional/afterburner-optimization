package com.afterburner.collision;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class CollisionKinds {
	public static final int KNOWN = 8;
	public static final int LARGE_SHAPE = 1;
	public static final int MOVING_PISTON = 2;
	public static final int FLUID = 4;

	private CollisionKinds() {
	}

	public interface Section {
		int afterburner$collisionKinds();

		boolean afterburner$mayHoldFluid();

		int afterburner$changes();
	}

	public static int of(BlockState state) {
		return (state.hasLargeCollisionShape() ? LARGE_SHAPE : 0) | (state.is(Blocks.MOVING_PISTON) ? MOVING_PISTON : 0)
				| (state.getFluidState().isEmpty() ? 0 : FLUID);
	}
}
