package com.afterburner.mixin.world;

import net.minecraft.world.gen.NoiseGeneratorImproved;
import net.minecraft.world.gen.NoiseGeneratorOctaves;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NoiseGeneratorOctaves.class)
public interface NoiseOctavesAccessor {
	@Accessor("generatorCollection")
	NoiseGeneratorImproved[] afterburner$octaves();
}
