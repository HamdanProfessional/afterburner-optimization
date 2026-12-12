package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.WaAquiferCheck;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import org.apache.commons.lang3.mutable.MutableDouble;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Aquifer.NoiseBasedAquifer.class)
public abstract class WaAquiferColumnMixin {
	@Unique
	private static final double AFTERBURNER$FLOWING = 1.0 - (144 - 100) / 25.0;

	@Shadow
	@Final
	private long[] aquiferLocationCache;
	@Shadow
	@Final
	private PositionalRandomFactory positionalRandomFactory;
	@Shadow
	@Final
	private Aquifer.FluidPicker globalFluidPicker;
	@Shadow
	@Final
	private int skipSamplingAboveY;
	@Shadow
	private boolean shouldScheduleFluidUpdate;

	@Shadow
	protected abstract int getIndex(int gridX, int gridY, int gridZ);

	@Shadow
	protected abstract Aquifer.FluidStatus getAquiferStatus(int index);

	@Shadow
	protected abstract double calculatePressure(DensityFunction.FunctionContext context, MutableDouble barrierNoiseValue, Aquifer.FluidStatus closest1, Aquifer.FluidStatus closest2);

	@Unique
	private final int[] afterburner$cellIndex = new int[12];
	@Unique
	private final int[] afterburner$cellY = new int[12];
	@Unique
	private final int[] afterburner$cellSideways = new int[12];
	@Unique
	private final MutableDouble afterburner$barrier = new MutableDouble(Double.NaN);
	@Unique
	private boolean afterburner$columnValid;
	@Unique
	private int afterburner$columnX, afterburner$columnZ, afterburner$columnAnchorY;

	@WrapMethod(method = "computeSubstance")
	private BlockState afterburner$compute(DensityFunction.FunctionContext context, double density, Operation<BlockState> original) {
		if (!WaAquiferCheck.COLUMNS || MixinFailures.failed(Features.FAST_AQUIFER)) return original.call(context, density);
		if (!WaAquiferCheck.CHECK) return this.afterburner$fast(context, density);
		BlockState fast = this.afterburner$fast(context, density);
		boolean fastFlag = this.shouldScheduleFluidUpdate;
		BlockState vanilla = original.call(context, density);
		WaAquiferCheck.compared(context.blockX(), context.blockY(), context.blockZ(), density, fast, fastFlag, vanilla, this.shouldScheduleFluidUpdate);
		return vanilla;
	}

	@Unique
	private BlockState afterburner$fast(DensityFunction.FunctionContext context, double density) {
		int blockX = context.blockX();
		int blockY = context.blockY();
		int blockZ = context.blockZ();
		if (density > 0.0) {
			this.shouldScheduleFluidUpdate = false;
			return null;
		}

		Aquifer.FluidStatus globalFluid = this.globalFluidPicker.computeFluid(blockX, blockY, blockZ);
		if (blockY > this.skipSamplingAboveY) {
			this.shouldScheduleFluidUpdate = false;
			return globalFluid.at(blockY);
		}

		if (globalFluid.at(blockY).is(Blocks.LAVA)) {
			this.shouldScheduleFluidUpdate = false;
			return SharedConstants.DEBUG_DISABLE_FLUID_GENERATION ? Blocks.AIR.defaultBlockState() : Blocks.LAVA.defaultBlockState();
		}

		int yAnchor = Math.floorDiv(blockY + 1, 12);
		if (!this.afterburner$columnValid || this.afterburner$columnX != blockX || this.afterburner$columnZ != blockZ || this.afterburner$columnAnchorY != yAnchor) {
			this.afterburner$buildColumn(blockX, blockZ, yAnchor);
		}

		int[] cellIndex = this.afterburner$cellIndex;
		int[] cellY = this.afterburner$cellY;
		int[] cellSideways = this.afterburner$cellSideways;
		int distanceSqr1 = Integer.MAX_VALUE;
		int distanceSqr2 = Integer.MAX_VALUE;
		int distanceSqr3 = Integer.MAX_VALUE;
		int distanceSqr4 = Integer.MAX_VALUE;
		int closestIndex1 = 0;
		int closestIndex2 = 0;
		int closestIndex3 = 0;
		int closestIndex4 = 0;

		for (int k = 0; k < 12; k++) {
			int index = cellIndex[k];
			int dy = cellY[k] - blockY;
			int newDistance = cellSideways[k] + dy * dy;
			if (distanceSqr1 >= newDistance) {
				closestIndex4 = closestIndex3;
				closestIndex3 = closestIndex2;
				closestIndex2 = closestIndex1;
				closestIndex1 = index;
				distanceSqr4 = distanceSqr3;
				distanceSqr3 = distanceSqr2;
				distanceSqr2 = distanceSqr1;
				distanceSqr1 = newDistance;
			} else if (distanceSqr2 >= newDistance) {
				closestIndex4 = closestIndex3;
				closestIndex3 = closestIndex2;
				closestIndex2 = index;
				distanceSqr4 = distanceSqr3;
				distanceSqr3 = distanceSqr2;
				distanceSqr2 = newDistance;
			} else if (distanceSqr3 >= newDistance) {
				closestIndex4 = closestIndex3;
				closestIndex3 = index;
				distanceSqr4 = distanceSqr3;
				distanceSqr3 = newDistance;
			} else if (distanceSqr4 >= newDistance) {
				closestIndex4 = index;
				distanceSqr4 = newDistance;
			}
		}

		Aquifer.FluidStatus closestStatus1 = this.getAquiferStatus(closestIndex1);
		double similarity12 = afterburner$similarity(distanceSqr1, distanceSqr2);
		BlockState fluidState = closestStatus1.at(blockY);
		BlockState actualFluidState = SharedConstants.DEBUG_DISABLE_FLUID_GENERATION ? Blocks.AIR.defaultBlockState() : fluidState;
		if (similarity12 <= 0.0) {
			if (similarity12 >= AFTERBURNER$FLOWING) {
				Aquifer.FluidStatus closestStatus2 = this.getAquiferStatus(closestIndex2);
				this.shouldScheduleFluidUpdate = !closestStatus1.equals(closestStatus2);
			} else {
				this.shouldScheduleFluidUpdate = false;
			}

			return actualFluidState;
		} else {
			if (fluidState.is(Blocks.WATER) && this.globalFluidPicker.computeFluid(blockX, blockY - 1, blockZ).at(blockY - 1).is(Blocks.LAVA)) {
				this.shouldScheduleFluidUpdate = true;
				return actualFluidState;
			}

			MutableDouble barrierNoiseValue = this.afterburner$barrier;
			barrierNoiseValue.setValue(Double.NaN);
			Aquifer.FluidStatus closestStatus2 = this.getAquiferStatus(closestIndex2);
			double barrier12 = similarity12 * this.calculatePressure(context, barrierNoiseValue, closestStatus1, closestStatus2);
			if (density + barrier12 > 0.0) {
				this.shouldScheduleFluidUpdate = false;
				return null;
			}

			Aquifer.FluidStatus closestStatus3 = this.getAquiferStatus(closestIndex3);
			double similarity13 = afterburner$similarity(distanceSqr1, distanceSqr3);
			if (similarity13 > 0.0) {
				double barrier13 = similarity12
						* similarity13
						* this.calculatePressure(context, barrierNoiseValue, closestStatus1, closestStatus3);
				if (density + barrier13 > 0.0) {
					this.shouldScheduleFluidUpdate = false;
					return null;
				}
			}

			double similarity23 = afterburner$similarity(distanceSqr2, distanceSqr3);
			if (similarity23 > 0.0) {
				double barrier23 = similarity12
						* similarity23
						* this.calculatePressure(context, barrierNoiseValue, closestStatus2, closestStatus3);
				if (density + barrier23 > 0.0) {
					this.shouldScheduleFluidUpdate = false;
					return null;
				}
			}

			boolean mayFlow12 = !closestStatus1.equals(closestStatus2);
			boolean mayFlow23 = similarity23 >= AFTERBURNER$FLOWING && !closestStatus2.equals(closestStatus3);
			boolean mayFlow13 = similarity13 >= AFTERBURNER$FLOWING && !closestStatus1.equals(closestStatus3);
			if (!mayFlow12 && !mayFlow23 && !mayFlow13) {
				this.shouldScheduleFluidUpdate = similarity13 >= AFTERBURNER$FLOWING
						&& afterburner$similarity(distanceSqr1, distanceSqr4) >= AFTERBURNER$FLOWING
						&& !closestStatus1.equals(this.getAquiferStatus(closestIndex4));
			} else {
				this.shouldScheduleFluidUpdate = true;
			}

			return actualFluidState;
		}
	}

	@Unique
	private void afterburner$buildColumn(int blockX, int blockZ, int yAnchor) {
		int xAnchor = (blockX - 5) >> 4;
		int zAnchor = (blockZ - 5) >> 4;
		int k = 0;
		for (int x1 = 0; x1 <= 1; x1++) {
			for (int y1 = -1; y1 <= 1; y1++) {
				for (int z1 = 0; z1 <= 1; z1++) {
					int spacedGridX = xAnchor + x1;
					int spacedGridY = yAnchor + y1;
					int spacedGridZ = zAnchor + z1;
					int index = this.getIndex(spacedGridX, spacedGridY, spacedGridZ);
					long existingLocation = this.aquiferLocationCache[index];
					long location;
					if (existingLocation != Long.MAX_VALUE) {
						location = existingLocation;
					} else {
						location = this.afterburner$locate(spacedGridX, spacedGridY, spacedGridZ);
						this.aquiferLocationCache[index] = location;
					}
					if (WaAquiferCheck.CHECK && location != this.afterburner$locate(spacedGridX, spacedGridY, spacedGridZ)) {
						WaAquiferCheck.badLocation(spacedGridX, spacedGridY, spacedGridZ);
					}

					int dx = BlockPos.getX(location) - blockX;
					int dz = BlockPos.getZ(location) - blockZ;
					this.afterburner$cellIndex[k] = index;
					this.afterburner$cellY[k] = BlockPos.getY(location);
					this.afterburner$cellSideways[k] = dx * dx + dz * dz;
					k++;
				}
			}
		}
		this.afterburner$columnX = blockX;
		this.afterburner$columnZ = blockZ;
		this.afterburner$columnAnchorY = yAnchor;
		this.afterburner$columnValid = true;
	}

	@Unique
	private long afterburner$locate(int spacedGridX, int spacedGridY, int spacedGridZ) {
		RandomSource random = this.positionalRandomFactory.at(spacedGridX, spacedGridY, spacedGridZ);
		return BlockPos.asLong(
				(spacedGridX << 4) + random.nextInt(10), spacedGridY * 12 + random.nextInt(9), (spacedGridZ << 4) + random.nextInt(10));
	}

	@Unique
	private static double afterburner$similarity(int distanceSqr1, int distanceSqr2) {
		return 1.0 - (distanceSqr2 - distanceSqr1) / 25.0;
	}
}
