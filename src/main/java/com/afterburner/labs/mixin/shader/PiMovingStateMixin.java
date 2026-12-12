package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.MovingBlockId;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(MovingBlockRenderState.class)
public class PiMovingStateMixin implements MovingBlockId {
	@Unique
	private int afterburner$field;

	@Override
	public int afterburner$field() {
		return this.afterburner$field;
	}

	@Override
	public void afterburner$field(int field) {
		this.afterburner$field = field;
	}
}
