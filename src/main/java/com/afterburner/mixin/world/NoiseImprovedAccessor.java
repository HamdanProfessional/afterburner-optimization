package com.afterburner.mixin.world;

import net.minecraft.world.gen.NoiseGeneratorImproved;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NoiseGeneratorImproved.class)
public interface NoiseImprovedAccessor {
	@Accessor("permutations")
	int[] afterburner$permutations();
}
