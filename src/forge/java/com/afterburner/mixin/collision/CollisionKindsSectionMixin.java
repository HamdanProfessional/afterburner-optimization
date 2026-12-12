package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.CollisionKinds;
import net.minecraft.world.level.block.Blocks;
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
public abstract class CollisionKindsSectionMixin implements CollisionKinds.Section {
	@Shadow
	@Final
	private PalettedContainer<BlockState> states;
	@Unique
	private volatile int afterburner$kinds;

	@Unique
	private volatile int afterburner$changes;

	@Override
	public int afterburner$changes() {
		return afterburner$changes;
	}

	@Override
	public int afterburner$collisionKinds() {
		return afterburner$known() & 3;
	}

	@Override
	public boolean afterburner$mayHoldFluid() {
		return (afterburner$known() & CollisionKinds.FLUID) != 0;
	}

	@Unique
	private int afterburner$known() {
		int kinds = afterburner$kinds;
		if (kinds != 0) return kinds;
		synchronized (this) {
			kinds = afterburner$kinds;
			if (kinds == 0) {
				kinds = CollisionKinds.KNOWN | (states.maybeHas(BlockState::hasLargeCollisionShape) ? CollisionKinds.LARGE_SHAPE : 0)
						| (states.maybeHas(state -> state.is(Blocks.MOVING_PISTON)) ? CollisionKinds.MOVING_PISTON : 0)
						| (states.maybeHas(state -> !state.getFluidState().isEmpty()) ? CollisionKinds.FLUID : 0);
				afterburner$kinds = kinds;
			}
		}
		return kinds;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
			at = @At("RETURN"))
	private void afterburner$addKinds(int x, int y, int z, BlockState state, boolean checkThreading, CallbackInfoReturnable<BlockState> cir) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		int kinds = afterburner$kinds;
		if (kinds == 0) return;
		int add = CollisionKinds.of(state);
		if ((add & ~kinds) == 0) return;
		synchronized (this) {
			if (afterburner$kinds != 0) afterburner$kinds |= add;
		}
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
			at = @At("RETURN"))
	private void afterburner$countChange(int x, int y, int z, BlockState state, boolean checkThreading, CallbackInfoReturnable<BlockState> cir) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		if (cir.getReturnValue() != state) afterburner$changes++;
	}

	@Inject(method = {"recalcBlockCounts", "read"}, at = @At("TAIL"))
	private void afterburner$forgetKinds(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		afterburner$kinds = 0;
		afterburner$changes++;
	}
}
