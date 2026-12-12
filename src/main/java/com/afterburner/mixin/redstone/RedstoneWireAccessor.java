package com.afterburner.mixin.redstone;

import net.minecraft.world.level.block.RedstoneWireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RedstoneWireBlock.class)
public interface RedstoneWireAccessor {
	@Accessor("shouldSignal")
	void afterburner$setShouldSignal(boolean shouldSignal);
}
