package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.WaFill;
import com.afterburner.worldgen.WaSection;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LevelChunkSection.class)
public abstract class WaSectionMixin implements WaSection {
	@Shadow
	private short nonEmptyBlockCount;
	@Shadow
	private short fluidCount;
	@Shadow
	private short tickingBlockCount;
	@Shadow
	private short tickingFluidCount;
	@Shadow
	@Final
	private PalettedContainer<BlockState> states;

	@Shadow
	public abstract BlockState setBlockState(int x, int y, int z, BlockState state, boolean checkThreading);

	@Override
	public void afterburner$setRun(int x, int yTop, int z, int n, BlockState state) {
		this.setBlockState(x, yTop, z, state, false);
		if (n <= 1) return;
		if (!WaFill.READY) {
			for (int k = 1; k < n; k++) this.setBlockState(x, yTop - k, z, state, false);
			return;
		}
		Object data = WaFill.data(this.states);
		BitStorage storage = WaFill.storage(data);
		Palette<BlockState> palette = WaFill.palette(data);
		int id = palette.idFor(state, PaletteResize.noResizeExpected());
		int index = (yTop << 8) | (z << 4) | x;
		int lastOld = -1;
		boolean lastAir = true;
		BlockState previous = null;
		for (int k = 1; k < n; k++) {
			index -= 256;
			int old = storage.getAndSet(index, id);
			if (old != lastOld) {
				lastOld = old;
				previous = palette.valueFor(old);
				lastAir = previous.isAir();
			}
			if (!lastAir) {
				this.nonEmptyBlockCount--;
				if (previous.isRandomlyTicking()) this.tickingBlockCount--;
				FluidState previousFluid = previous.getFluidState();
				if (!previousFluid.isEmpty()) {
					this.fluidCount--;
					if (previousFluid.isRandomlyTicking()) this.tickingFluidCount--;
				}
			}
		}
		if (!state.isAir()) {
			int m = n - 1;
			this.nonEmptyBlockCount += (short) m;
			if (state.isRandomlyTicking()) this.tickingBlockCount += (short) m;
			FluidState fluid = state.getFluidState();
			if (!fluid.isEmpty()) {
				this.fluidCount += (short) m;
				if (fluid.isRandomlyTicking()) this.tickingFluidCount += (short) m;
			}
		}
	}

	@Override
	public int[] afterburner$counts() {
		return new int[]{this.nonEmptyBlockCount, this.fluidCount, this.tickingBlockCount, this.tickingFluidCount};
	}
}
