package com.afterburner.mixin.entity;

import com.afterburner.entity.EpChecks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class EpClimbStateMixin implements EpChecks.ClimbState {
	@Unique
	private volatile int afterburner$climb;

	@Override
	public int afterburner$climb() {
		return afterburner$climb;
	}

	@Override
	public void afterburner$setClimb(int value) {
		afterburner$climb = value;
	}
}
