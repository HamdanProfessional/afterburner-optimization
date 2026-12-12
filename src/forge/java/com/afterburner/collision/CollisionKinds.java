package com.afterburner.collision;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class CollisionKinds {
	public static final int KNOWN = 4;
	public static final int LARGE_SHAPE = 1;
	public static final int MOVING_PISTON = 2;

	private CollisionKinds() {
	}

	public interface Section {
		int afterburner$collisionKinds();

		int afterburner$changes();
	}

	public static int of(BlockState state) {
		return (state.hasLargeCollisionShape() ? LARGE_SHAPE : 0) | (state.is(Blocks.MOVING_PISTON) ? MOVING_PISTON : 0);
	}
}
