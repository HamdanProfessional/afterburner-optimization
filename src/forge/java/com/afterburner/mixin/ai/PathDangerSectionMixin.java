package com.afterburner.mixin.ai;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.ai.PathDanger;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunkSection.class)
public abstract class PathDangerSectionMixin implements PathDanger.Section {
	@Shadow
	@Final
	private PalettedContainer<BlockState> states;
	@Unique
	private int afterburner$dangerEpoch;
	@Unique
	private int afterburner$danger;

	@Override
	public boolean afterburner$pathDanger() {
		int epoch = PathDanger.epoch();
		if (afterburner$dangerEpoch != epoch) {
			int[] count = new int[1];
			states.count((state, n) -> {
				if (PathDanger.dangerous(state)) count[0] += n;
			});
			afterburner$danger = count[0];
			afterburner$dangerEpoch = epoch;
		}
		return afterburner$danger > 0;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
			at = @At("RETURN"))
	private void afterburner$countDanger(int x, int y, int z, BlockState state, boolean checkThreading, CallbackInfoReturnable<BlockState> cir) {
		if (MixinFailures.failed(Features.FAST_PATHFINDING)) return;
		if (afterburner$dangerEpoch != PathDanger.epoch()) return;
		BlockState previous = cir.getReturnValue();
		if (previous == state) return;
		if (PathDanger.dangerous(previous)) afterburner$danger--;
		if (PathDanger.dangerous(state)) afterburner$danger++;
	}

	@Inject(method = {"recalcBlockCounts", "read"}, at = @At("TAIL"))
	private void afterburner$recount(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_PATHFINDING)) return;
		afterburner$dangerEpoch = 0;
	}
}
