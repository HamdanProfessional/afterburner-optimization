package com.afterburner.bench.mixin;

import com.afterburner.bench.RsTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class RsTraceStateMixin {
	@Inject(method = "handleNeighborChanged", at = @At("HEAD"))
	private void afterburner$traceNeighbor(Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston, CallbackInfo ci) {
		if (RsTrace.ON) {
			RsTrace.log("N", pos.getX() + "," + pos.getY() + "," + pos.getZ() + " " + Block.getId(((BlockState) (Object) this)) + " from " + Block.getId(block.defaultBlockState()) + " " + (orientation == null ? "-" : "O") + " " + movedByPiston);
		}
	}

	@Inject(method = "updateShape", at = @At("HEAD"))
	private void afterburner$traceShape(LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir, BlockPos neighbourPos, BlockState neighbourState, RandomSource random, CallbackInfoReturnable<BlockState> cir) {
		if (RsTrace.ON) {
			RsTrace.log("U", pos.getX() + "," + pos.getY() + "," + pos.getZ() + " " + Block.getId(((BlockState) (Object) this)) + " " + dir + " " + neighbourPos.getX() + "," + neighbourPos.getY() + "," + neighbourPos.getZ() + " " + Block.getId(neighbourState));
		}
	}
}
