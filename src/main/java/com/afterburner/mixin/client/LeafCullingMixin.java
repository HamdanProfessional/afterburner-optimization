package com.afterburner.mixin.client;

import com.afterburner.DevCounters;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockLeaves.class)
public abstract class LeafCullingMixin {
	@Shadow
	protected boolean leavesFancy;

	@Inject(method = "shouldSideBeRendered", at = @At("RETURN"), cancellable = true)
	private void afterburner$cullDeepLeaves(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side, CallbackInfoReturnable<Boolean> cir) {
		if (!leavesFancy || !cir.getReturnValueZ()) return;
		BlockPos next = pos.offset(side);
		if (!(world.getBlockState(next).getBlock() instanceof BlockLeaves)) return;
		IBlockState past = world.getBlockState(next.offset(side));
		if (past.getBlock() instanceof BlockLeaves || past.isOpaqueCube()) {
			cir.setReturnValue(false);
			if (DevCounters.ON) DevCounters.LEAF_FACES_LEFT_OUT.increment();
		}
	}
}
