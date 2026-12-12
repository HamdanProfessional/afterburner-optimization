package com.afterburner.mixin.redstone;

import com.afterburner.Checks;
import java.util.EnumSet;
import net.minecraft.block.BlockRedstoneWire;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockRedstoneWire.class)
public abstract class WirePowerMixin {
	@Shadow
	private boolean canProvidePower;

	@Shadow
	private boolean isPowerSourceAt(IBlockAccess world, BlockPos pos, EnumFacing side) {
		throw new AssertionError();
	}

	@Inject(method = "getWeakPower", at = @At("HEAD"), cancellable = true)
	private void ab$askedSide(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side, CallbackInfoReturnable<Integer> cir) {
		if ((Object) getClass() != BlockRedstoneWire.class || !canProvidePower) return;
		int power = state.getValue(BlockRedstoneWire.POWER);
		if (power == 0 || side == EnumFacing.UP) return;
		int answer;
		if (side == EnumFacing.DOWN) {
			answer = 0;
		} else if (isPowerSourceAt(world, pos, side)) {
			answer = isPowerSourceAt(world, pos, side.rotateYCCW()) || isPowerSourceAt(world, pos, side.rotateY()) ? 0 : power;
		} else if (isPowerSourceAt(world, pos, side.rotateYCCW()) || isPowerSourceAt(world, pos, side.rotateY())) {
			answer = 0;
		} else {
			answer = isPowerSourceAt(world, pos, side.getOpposite()) ? 0 : power;
		}
		if (Checks.REDSTONE.on) {
			int game = ab$gameAnswer(world, pos, side, power);
			Checks.REDSTONE.count(game == answer, pos + " " + side + " " + game + " vs " + answer);
		}
		cir.setReturnValue(answer);
	}

	@Unique
	private int ab$gameAnswer(IBlockAccess world, BlockPos pos, EnumFacing side, int power) {
		EnumSet<EnumFacing> set = EnumSet.noneOf(EnumFacing.class);
		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
			if (isPowerSourceAt(world, pos, facing)) set.add(facing);
		}
		if (side.getAxis().isHorizontal() && set.isEmpty()) return power;
		if (set.contains(side) && !set.contains(side.rotateYCCW()) && !set.contains(side.rotateY())) return power;
		return 0;
	}
}
