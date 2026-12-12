package com.afterburner.mixin.redstone;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.redstone.RsWireMemo;
import com.afterburner.redstone.WireReads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.redstone.DefaultRedstoneWireEvaluator;
import net.minecraft.world.level.redstone.RedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DefaultRedstoneWireEvaluator.class)
public abstract class WireEvaluatorMixin extends RedstoneWireEvaluator {
	@Unique
	private final WireReads afterburner$reads = new WireReads();
	@Unique
	private int afterburner$ours = -1;

	protected WireEvaluatorMixin(RedStoneWireBlock wireBlock) {
		super(wireBlock);
	}

	@Inject(method = "calculateTargetStrength", at = @At("HEAD"), cancellable = true)
	private void afterburner$readOnce(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.FAST_REDSTONE)) return;
		if (((Object) this).getClass() != DefaultRedstoneWireEvaluator.class || this.wireBlock.getClass() != RedStoneWireBlock.class || this.afterburner$reads.busy()) {
			return;
		}
		boolean memo = Features.WIRE_MEMO.enabled() && !MixinFailures.failed(Features.WIRE_MEMO);
		int token = memo ? RsWireMemo.begin(level, pos) : 0;
		if (token != 0) {
			int remembered = RsWireMemo.lookup(token, pos.asLong());
			if (remembered >= 0) {
				RsWireMemo.end();
				if (WireReads.CHECK) {
					this.afterburner$ours = remembered;
				} else {
					cir.setReturnValue(remembered);
				}
				return;
			}
		}
		int strength = this.afterburner$reads.targetStrength(level, pos, this.wireBlock);
		if (token != 0) {
			if (!this.afterburner$reads.tainted()) RsWireMemo.store(token, pos.asLong(), strength, this.afterburner$reads.readMask());
			RsWireMemo.end();
		}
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
