package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.SurfaceReach;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SurfaceRules.Context.class)
public abstract class SurfaceLevelMixin implements SurfaceReach.Levels {
	@Shadow
	protected abstract int getMinSurfaceLevel();

	@Override
	public int afterburner$minSurfaceLevel() {
		return this.getMinSurfaceLevel();
	}
}
