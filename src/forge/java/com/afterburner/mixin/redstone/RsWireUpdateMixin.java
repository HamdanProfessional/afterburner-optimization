package com.afterburner.mixin.redstone;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.redstone.RsWireOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.DefaultRedstoneWireEvaluator;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.redstone.RedstoneWireEvaluator;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DefaultRedstoneWireEvaluator.class)
public abstract class RsWireUpdateMixin extends RedstoneWireEvaluator {
	protected RsWireUpdateMixin(RedStoneWireBlock wireBlock) {
		super(wireBlock);
	}

	@Shadow
	private int calculateTargetStrength(Level level, BlockPos pos) {
		throw new AssertionError();
	}

	@Inject(method = "updatePowerStrength", at = @At("HEAD"), cancellable = true)
	private void afterburner$arrayOrder(Level level, BlockPos pos, BlockState state, @Nullable Orientation orientation, boolean skipShapeUpdates, CallbackInfo ci) {
		if (MixinFailures.failed(Features.WIRE_UPDATE_ORDER)) return;
		if (((Object) this).getClass() != DefaultRedstoneWireEvaluator.class || this.wireBlock.getClass() != RedStoneWireBlock.class) return;
		int targetStrength = this.calculateTargetStrength(level, pos);
		if (state.getValue(RedStoneWireBlock.POWER) != targetStrength) {
			if (level.getBlockState(pos) == state) {
				level.setBlock(pos, state.setValue(RedStoneWireBlock.POWER, targetStrength), 2);
			}
			RsWireOrder.updateNeighbors(level, pos, this.wireBlock);
		}
		ci.cancel();
	}
}
