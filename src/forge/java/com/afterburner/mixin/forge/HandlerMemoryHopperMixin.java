package com.afterburner.mixin.forge;

import com.afterburner.entity.HandlerMemory;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(HopperBlockEntity.class)
public abstract class HandlerMemoryHopperMixin implements HandlerMemory.Remembered {
	@Unique
	private HandlerMemory.@Nullable Found afterburner$handlerBelow;
	@Unique
	private HandlerMemory.@Nullable Found afterburner$handlerAbove;

	@Override
	public HandlerMemory.@Nullable Found afterburner$handler(boolean above) {
		return above ? afterburner$handlerAbove : afterburner$handlerBelow;
	}

	@Override
	public void afterburner$handler(boolean above, HandlerMemory.@Nullable Found found) {
		if (above) afterburner$handlerAbove = found;
		else afterburner$handlerBelow = found;
	}
}
