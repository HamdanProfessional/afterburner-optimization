package com.afterburner.mixin.tick;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Level.class)
public interface RandValueAccessor {
	@Accessor("randValue")
	int afterburner$randValue();

	@Accessor("randValue")
	void afterburner$setRandValue(int value);
}
