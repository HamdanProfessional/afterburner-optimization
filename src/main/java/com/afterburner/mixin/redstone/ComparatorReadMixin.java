package com.afterburner.mixin.redstone;

import com.afterburner.Checks;
import net.minecraft.block.BlockRedstoneComparator;
import net.minecraft.block.BlockRedstoneDiode;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityComparator;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockRedstoneComparator.class)
public abstract class ComparatorReadMixin extends BlockRedstoneDiode {
	protected ComparatorReadMixin(boolean powered) {
		super(powered);
	}

	@Shadow
	private int calculateOutput(World world, BlockPos pos, IBlockState state) {
		throw new AssertionError();
	}

	@Inject(method = "updateState", at = @At("HEAD"), cancellable = true)
	private void ab$readOnce(World world, BlockPos pos, IBlockState state, CallbackInfo ci) {
		if ((Object) getClass() != BlockRedstoneComparator.class) return;
		ci.cancel();
		if (world.isBlockTickPending(pos, this)) return;
		int input = calculateInputStrength(world, pos, state);
		int sides = -1;
		int output;
		if (state.getValue(BlockRedstoneComparator.MODE) == BlockRedstoneComparator.Mode.SUBTRACT) {
			sides = getPowerOnSides(world, pos, state);
			output = Math.max(input - sides, 0);
		} else {
			output = input;
		}
		TileEntity te = world.getTileEntity(pos);
		int was = te instanceof TileEntityComparator ? ((TileEntityComparator) te).getOutputSignal() : 0;
		boolean change = output != was;
		if (!change) {
			boolean on;
			if (input >= 15) {
				on = true;
			} else if (input == 0) {
				on = false;
			} else {
				if (sides < 0) sides = getPowerOnSides(world, pos, state);
				on = sides == 0 || input >= sides;
			}
			change = isPowered(state) != on;
		}
		if (Checks.RS_COMPARATOR.on) {
			boolean game = calculateOutput(world, pos, state) != was || isPowered(state) != shouldBePowered(world, pos, state);
			Checks.RS_COMPARATOR.count(game == change, pos);
		}
		if (change) {
			world.updateBlockTick(pos, this, 2, isFacingTowardsRepeater(world, pos, state) ? -1 : 0);
		}
	}
}
