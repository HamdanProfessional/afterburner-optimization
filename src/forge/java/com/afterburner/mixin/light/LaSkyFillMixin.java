package com.afterburner.mixin.light;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.light.LaStats;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(SkyLightEngine.class)
public abstract class LaSkyFillMixin extends LightEngine {
	@Unique
	private @Nullable DataLayer afterburner$filled;
	@Unique
	private int afterburner$highest;
	@Unique
	private boolean afterburner$highestKnown;
	@Unique
	private @Nullable List<DataLayer> afterburner$toCheck;

	@Shadow
	@Final
	private ChunkSkyLightSources emptyChunkSources;

	private LaSkyFillMixin() {
		super(null, null);
	}

	@Shadow
	private @Nullable ChunkSkyLightSources getChunkSources(int chunkX, int chunkZ) {
		throw new AssertionError();
	}

	@Inject(method = "propagateLightSources", at = @At("HEAD"))
	private void afterburner$begin(ChunkPos pos, CallbackInfo ci) {
		afterburner$highestKnown = false;
		afterburner$filled = null;
	}

	@Inject(method = "propagateLightSources", at = @At("RETURN"))
	private void afterburner$end(ChunkPos pos, CallbackInfo ci) {
		afterburner$filled = null;
		if (afterburner$toCheck != null) {
			for (DataLayer layer : afterburner$toCheck) {
				LaStats.SKY_CHECKED.incrementAndGet();
				boolean all15 = true;
				for (int i = 0; i < 4096 && all15; i++) all15 = layer.get(i & 15, i >> 8, i >> 4 & 15) == 15;
				if (!all15) {
					if (LaStats.SKY_WRONG.getAndIncrement() == 0) com.afterburner.Afterburner.LOGGER.error("Sky fill check: a section the fill would have filled is not all 15 (chunk {})", pos);
				}
			}
			afterburner$toCheck.clear();
		}
	}

	@WrapOperation(method = "propagateLightSources", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/lighting/SkyLightSectionStorage;getDataLayerToWrite(J)Lnet/minecraft/world/level/chunk/DataLayer;"))
	private @Nullable DataLayer afterburner$layer(SkyLightSectionStorage storage, long sectionNode, Operation<DataLayer> original) {
		DataLayer layer = original.call(storage, sectionNode);
		afterburner$filled = null;
		if (layer != null && !MixinFailures.failed(Features.FAST_LIGHT)) {
			if (!afterburner$highestKnown) {
				ChunkSkyLightSources sources = getChunkSources(SectionPos.x(sectionNode), SectionPos.z(sectionNode));
				afterburner$highest = (sources != null ? sources : emptyChunkSources).getHighestLowestSourceY();
				afterburner$highestKnown = true;
			}
			if (afterburner$highest <= SectionPos.sectionToBlockCoord(SectionPos.y(sectionNode))) {
				if (LaStats.CHECK_SKY_FILL) {
					if (afterburner$toCheck == null) afterburner$toCheck = new ArrayList<>();
					afterburner$toCheck.add(layer);
				} else {
					layer.fill(15);
					afterburner$filled = layer;
					LaStats.SKY_FILLED.incrementAndGet();
				}
			}
		}
		return layer;
	}

	@WrapOperation(method = "propagateLightSources", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/DataLayer;set(IIII)V"))
	private void afterburner$set(DataLayer layer, int x, int y, int z, int value, Operation<Void> original) {
		if (layer != afterburner$filled || value != 15) original.call(layer, x, y, z, value);
	}
}
