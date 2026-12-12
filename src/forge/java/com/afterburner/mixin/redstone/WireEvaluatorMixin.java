package com.afterburner.mixin.redstone;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.redstone.WireReads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.redstone.DefaultRedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DefaultRedstoneWireEvaluator.class)
public abstract class WireEvaluatorMixin {
	@Unique
	private final WireReads afterburner$reads = new WireReads();
	@Unique
	private RedStoneWireBlock afterburner$wire;
	@Unique
	private int afterburner$ours = -1;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void afterburner$wire(RedStoneWireBlock wire, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_REDSTONE)) return;
		this.afterburner$wire = wire;
	}

	@Inject(method = "calculateTargetStrength", at = @At("HEAD"), cancellable = true)
	private void afterburner$readOnce(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.FAST_REDSTONE)) return;
		if (this.afterburner$wire.getClass() != RedStoneWireBlock.class || this.afterburner$reads.busy()) {
			return;
		}
		int strength = this.afterburner$reads.targetStrength(level, pos, this.afterburner$wire);
		if (WireReads.CHECK) {
			this.afterburner$ours = strength;
		} else {
			cir.setReturnValue(strength);
		}
	}

	@Inject(method = "calculateTargetStrength", at = @At("RETURN"))
	private void afterburner$check(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.FAST_REDSTONE)) return;
		if (WireReads.CHECK && this.afterburner$ours >= 0) {
			WireReads.checked(pos, "power", this.afterburner$ours, cir.getReturnValueI());
			this.afterburner$ours = -1;
		}
	}
}
