package com.afterburner.mixin.redstone;

import net.minecraft.world.level.block.RedStoneWireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RedStoneWireBlock.class)
public interface RedstoneWireAccessor {
	@Accessor("shouldSignal")
	void afterburner$setShouldSignal(boolean shouldSignal);
}
