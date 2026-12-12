package com.afterburner.mixin.ai;

import com.afterburner.ai.PathDanger;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class PathDangerStateMixin implements PathDanger.State {
	@Unique
	private int afterburner$pathDanger;

	@Override
	public int afterburner$pathDanger() {
		return afterburner$pathDanger;
	}

	@Override
	public void afterburner$setPathDanger(int value) {
		afterburner$pathDanger = value;
	}
}
