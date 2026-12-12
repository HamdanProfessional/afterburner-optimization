package com.afterburner.labs.mixin.lod;

import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BiomeManager.class)
public interface BiomeSeedAccessor {
	@Accessor("biomeZoomSeed")
	long afterburner$biomeZoomSeed();
}
