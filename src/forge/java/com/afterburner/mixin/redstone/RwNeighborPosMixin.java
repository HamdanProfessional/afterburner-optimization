package com.afterburner.mixin.redstone;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.redstone.RwNeighborPos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.ExperimentalRedstoneUtils;
import net.minecraft.world.level.redstone.NeighborUpdater;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.level.redstone.CollectingNeighborUpdater$MultiNeighborUpdate")
public abstract class RwNeighborPosMixin {
	@Shadow
	@Final
	private BlockPos sourcePos;
	@Shadow
	@Final
	private Block sourceBlock;
	@Shadow
	private @Nullable Orientation orientation;
	@Shadow
	@Final
	private @Nullable Direction skipDirection;
	@Shadow
	private int idx;
	@Unique
	private BlockPos.MutableBlockPos afterburner$scratch;

	@Inject(method = "runNext", at = @At("HEAD"), cancellable = true)
	private void afterburner$sharedPos(Level level, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.NEIGHBOR_POS)) return;
		Direction direction = NeighborUpdater.UPDATE_ORDER[this.idx++];
		if (this.afterburner$scratch == null) this.afterburner$scratch = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos mutable = this.afterburner$scratch;
		mutable.setWithOffset(this.sourcePos, direction);
		BlockState state = level.getBlockState(mutable);
		boolean shared = RwNeighborPos.ignoresNeighbor(state.getBlock());
		if (RwNeighborPos.COUNT) {
			if (shared) RwNeighborPos.shared++;
			else RwNeighborPos.allocated++;
		}
		BlockPos neighborPos = shared ? mutable : this.sourcePos.relative(direction);
		Orientation orientation = null;
		if (level.enabledFeatures().contains(FeatureFlags.REDSTONE_EXPERIMENTS)) {
			if (this.orientation == null) {
				this.orientation = ExperimentalRedstoneUtils.initialOrientation(level, this.skipDirection == null ? null : this.skipDirection.getOpposite(), null);
			}
			orientation = this.orientation.withFront(direction);
		}
		NeighborUpdater.executeUpdate(level, state, neighborPos, this.sourceBlock, orientation, false);
		if (this.idx < NeighborUpdater.UPDATE_ORDER.length && NeighborUpdater.UPDATE_ORDER[this.idx] == this.skipDirection) {
			this.idx++;
		}
		cir.setReturnValue(this.idx < NeighborUpdater.UPDATE_ORDER.length);
	}
}
