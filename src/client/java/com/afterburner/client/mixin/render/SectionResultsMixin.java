package com.afterburner.client.mixin.render;

import com.afterburner.client.render.RegionMesh;
import com.afterburner.client.render.RegionResults;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(SectionCompiler.Results.class)
public class SectionResultsMixin implements RegionResults {
	@Unique
	private int afterburner$regionSlot = -1;
	@Unique
	private long afterburner$regionKey = RegionMesh.NO_REGION;

	@Override
	public int afterburner$regionSlot() {
		return afterburner$regionSlot;
	}

	@Override
	public void afterburner$setRegionSlot(int slot) {
		afterburner$regionSlot = slot;
	}

	@Override
	public long afterburner$regionKey() {
		return afterburner$regionKey;
	}

	@Override
	public void afterburner$setRegionKey(long key) {
		afterburner$regionKey = key;
	}
}
