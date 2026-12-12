package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.BiomeArea;
import net.minecraft.server.level.WorldGenRegion;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(WorldGenRegion.class)
public abstract class WgBiomeAreaRegionMixin implements BiomeArea.Region {
	@Unique
	private @Nullable BiomeArea afterburner$biomeArea;

	@Override
	public @Nullable BiomeArea afterburner$biomeArea() {
		return this.afterburner$biomeArea;
	}

	@Override
	public void afterburner$setBiomeArea(@Nullable BiomeArea area) {
		this.afterburner$biomeArea = area;
	}
}
