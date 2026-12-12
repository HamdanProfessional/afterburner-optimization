package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.SurfacePrefill;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ProtoChunk.class)
public abstract class WdPrefillChunkMixin implements SurfacePrefill.PrefilledChunk {
	@Unique
	private SurfacePrefill.@Nullable Plan afterburner$prefillPlan;

	@Override
	public SurfacePrefill.@Nullable Plan afterburner$prefill() {
		return this.afterburner$prefillPlan;
	}

	@Override
	public void afterburner$setPrefill(SurfacePrefill.@Nullable Plan plan) {
		this.afterburner$prefillPlan = plan;
	}
}
