package com.afterburner.bench.mixin;

import com.afterburner.bench.RsTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class RsTraceServerMixin {
	@Inject(method = "blockEvent", at = @At("HEAD"))
	private void afterburner$traceEventAdd(BlockPos pos, Block block, int a, int b, CallbackInfo ci) {
		if (RsTrace.ON) RsTrace.log("E+", pos.getX() + "," + pos.getY() + "," + pos.getZ() + " " + Block.getId(block.defaultBlockState()) + " " + a + " " + b);
	}

	@Inject(method = "doBlockEvent", at = @At("HEAD"))
	private void afterburner$traceEventRun(BlockEventData data, CallbackInfoReturnable<Boolean> cir) {
		if (RsTrace.ON) {
			BlockPos pos = data.pos();
			RsTrace.log("E!", pos.getX() + "," + pos.getY() + "," + pos.getZ() + " " + Block.getId(data.block().defaultBlockState()) + " " + data.paramA() + " " + data.paramB());
		}
	}

	@Inject(method = "tickBlock", at = @At("HEAD"))
	private void afterburner$traceTickBlock(BlockPos pos, Block type, CallbackInfo ci) {
		if (RsTrace.ON) RsTrace.log("T!", pos.getX() + "," + pos.getY() + "," + pos.getZ() + " " + Block.getId(type.defaultBlockState()));
	}

	@Inject(method = "tickFluid", at = @At("HEAD"))
	private void afterburner$traceTickFluid(BlockPos pos, Fluid type, CallbackInfo ci) {
		if (RsTrace.ON) RsTrace.log("TF!", pos.getX() + "," + pos.getY() + "," + pos.getZ() + " " + RsTrace.name(type));
	}
}
