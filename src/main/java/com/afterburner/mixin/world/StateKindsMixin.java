package com.afterburner.mixin.world;

import com.afterburner.world.SectionKinds;
import com.afterburner.world.StateKinds;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockStateContainer.StateImplementation.class)
public abstract class StateKindsMixin implements StateKinds {
	@Unique
	private byte ab$kinds;

	@Override
	public int ab$kinds() {
		int kinds = ab$kinds;
		if (kinds == 0) {
			kinds = SectionKinds.compute((IBlockState) this) | 0x40;
			ab$kinds = (byte) kinds;
		}
		return kinds & 0x3F;
	}
}
