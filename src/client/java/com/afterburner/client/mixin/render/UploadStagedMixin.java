package com.afterburner.client.mixin.render;

import com.afterburner.client.render.UploadBudget;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(UberGpuBuffer.class)
public abstract class UploadStagedMixin implements UploadBudget.Staged {
	@Shadow
	@Final
	private Object2ObjectOpenHashMap<Object, Object> stagedAllocations;
	@Shadow
	@Final
	private ObjectOpenHashSet<Object> skippedStagedAllocations;

	@Override
	public Object2ObjectOpenHashMap<Object, Object> afterburner$staged() {
		return stagedAllocations;
	}

	@Override
	public ObjectOpenHashSet<Object> afterburner$skipped() {
		return skippedStagedAllocations;
	}
}
