package com.afterburner.mixin.worldgen;

import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(XoroshiroRandomSource.XoroshiroPositionalRandomFactory.class)
public interface XoroshiroFactoryAccessor {
	@Accessor("seedLo")
	long afterburner$seedLo();

	@Accessor("seedHi")
	long afterburner$seedHi();
}
