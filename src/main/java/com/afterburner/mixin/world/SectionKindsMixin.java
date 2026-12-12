package com.afterburner.mixin.world;

import com.afterburner.world.KindCounts;
import com.afterburner.world.SectionKinds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.chunk.BlockStateContainer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExtendedBlockStorage.class)
public abstract class SectionKindsMixin implements KindCounts {
	@Shadow
	@Final
	private BlockStateContainer data;

	@Unique
	private boolean ab$counted;
	@Unique
	private int ab$fluids;
	@Unique
	private int ab$burning;
	@Unique
	private int ab$pathDangers;
	@Unique
	private int ab$farmland;
	@Unique
	private int ab$doors;
	@Unique
	private int ab$seats;
	@Unique
	private int ab$version;
	@Unique
	private long ab$fluidStamp;

	@Redirect(method = "set", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/chunk/BlockStateContainer;set(IIILnet/minecraft/block/state/IBlockState;)V"), require = 0)
	private void ab$set(BlockStateContainer container, int x, int y, int z, IBlockState state) {
		ab$version++;
		if (ab$counted) {
			int before = SectionKinds.kindsOf(container.get(x, y, z));
			int after = SectionKinds.kindsOf(state);
			if (before != after) {
				ab$add(before, -1);
				ab$add(after, 1);
				if ((after & SectionKinds.FLUID) != 0 && (before & SectionKinds.FLUID) == 0) ab$fluidStamp = SectionKinds.CLOCK.incrementAndGet();
			}
		}
		container.set(x, y, z, state);
	}

	@Inject(method = "recalculateRefCounts", at = @At("TAIL"))
	private void ab$replaced(CallbackInfo ci) {
		ab$counted = false;
		ab$version++;
	}

	@Unique
	private void ab$add(int kinds, int by) {
		if ((kinds & SectionKinds.FLUID) != 0) ab$fluids += by;
		if ((kinds & SectionKinds.BURN) != 0) ab$burning += by;
		if ((kinds & SectionKinds.PATH) != 0) ab$pathDangers += by;
		if ((kinds & SectionKinds.FARM) != 0) ab$farmland += by;
		if ((kinds & SectionKinds.DOOR) != 0) ab$doors += by;
		if ((kinds & SectionKinds.SEAT) != 0) ab$seats += by;
	}

	@Override
	public int ab$count(int kind) {
		if (!ab$counted) {
			ab$fluids = ab$burning = ab$pathDangers = ab$farmland = ab$doors = ab$seats = 0;
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						int kinds = SectionKinds.kindsOf(data.get(x, y, z));
						if (kinds != 0) ab$add(kinds, 1);
					}
				}
			}
			ab$fluidStamp = SectionKinds.CLOCK.incrementAndGet();
			ab$counted = true;
		}
		switch (kind) {
			case SectionKinds.FLUID:
				return ab$fluids;
			case SectionKinds.BURN:
				return ab$burning;
			case SectionKinds.PATH:
				return ab$pathDangers;
			case SectionKinds.FARM:
				return ab$farmland;
			case SectionKinds.DOOR:
				return ab$doors;
			case SectionKinds.SEAT:
				return ab$seats;
			default:
				throw new IllegalArgumentException("kind " + kind);
		}
	}

	@Override
	public int ab$version() {
		return ab$version;
	}

	@Override
	public long ab$fluidStamp() {
		return ab$counted ? ab$fluidStamp : Long.MAX_VALUE;
	}
}
