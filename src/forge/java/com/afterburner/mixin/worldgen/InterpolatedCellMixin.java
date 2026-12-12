package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.CellLerp;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.op.InterpolatedFunction$Sampler")
public abstract class InterpolatedCellMixin {
	@Shadow
	@Final
	private int cellSizeXz;
	@Shadow
	@Final
	private int cellSizeY;
	@Shadow
	@Final
	private float cellSizeXzInv;
	@Shadow
	@Final
	private float cellSizeYInv;

	@Inject(method = "fillCell", at = @At("HEAD"), cancellable = true)
	private void afterburner$fourColumns(DensityBuffer outputBuffer, DensityVolume outputVolume, DensityVolume cellVolume, int cellX, int cellY,
			int cellZ, float v000, float v100, float v010, float v110, float v001, float v101, float v011, float v111, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_NOISE)) return;
		int cellOutputX = cellVolume.blockX(cellX) - outputVolume.minBlockX();
		int cellOutputY = cellVolume.blockY(cellY) - outputVolume.minBlockY();
		int cellOutputZ = cellVolume.blockZ(cellZ) - outputVolume.minBlockZ();
		if (CellLerp.CHECK) {
			CellLerp.fill(CellLerp.spare(outputBuffer), outputVolume, cellOutputX, cellOutputY, cellOutputZ, this.cellSizeXz, this.cellSizeY,
					this.cellSizeXzInv, this.cellSizeYInv, v000, v100, v010, v110, v001, v101, v011, v111);
			return;
		}
		CellLerp.fill(outputBuffer, outputVolume, cellOutputX, cellOutputY, cellOutputZ, this.cellSizeXz, this.cellSizeY, this.cellSizeXzInv,
				this.cellSizeYInv, v000, v100, v010, v110, v001, v101, v011, v111);
		ci.cancel();
	}

	@Inject(method = "fillCell", at = @At("TAIL"))
	private void afterburner$compare(DensityBuffer outputBuffer, DensityVolume outputVolume, DensityVolume cellVolume, int cellX, int cellY,
			int cellZ, float v000, float v100, float v010, float v110, float v001, float v101, float v011, float v111, CallbackInfo ci) {
		if (!CellLerp.CHECK || MixinFailures.failed(Features.FAST_NOISE)) return;
		CellLerp.compare(CellLerp.spare(outputBuffer), outputBuffer, outputVolume, cellVolume.blockX(cellX) - outputVolume.minBlockX(),
				cellVolume.blockY(cellY) - outputVolume.minBlockY(), cellVolume.blockZ(cellZ) - outputVolume.minBlockZ(), this.cellSizeXz,
				this.cellSizeY);
	}
}
