package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.CollisionKinds;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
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
		int kinds = afterburner$kinds;
		if (kinds != 0) return kinds & 3;
		synchronized (this) {
			kinds = afterburner$kinds;
			if (kinds == 0) {
				kinds = CollisionKinds.KNOWN | (states.maybeHas(BlockState::hasLargeCollisionShape) ? CollisionKinds.LARGE_SHAPE : 0)
						| (states.maybeHas(state -> state.is(Blocks.MOVING_PISTON)) ? CollisionKinds.MOVING_PISTON : 0);
				afterburner$kinds = kinds;
			}
		}
		return kinds & 3;
	}

	@ModifyReturnValue(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
			at = @At("RETURN"))
	private BlockState afterburner$blockSet(BlockState previous, @Local(argsOnly = true) BlockState state) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return previous;
		int kinds = afterburner$kinds;
		if (kinds != 0) {
			int add = CollisionKinds.of(state);
			if ((add & ~kinds) != 0) {
				synchronized (this) {
					if (afterburner$kinds != 0) afterburner$kinds |= add;
				}
			}
		}
		if (previous != state) afterburner$changes++;
		return previous;
	}

	@Inject(method = {"recalcBlockCounts", "read"}, at = @At("TAIL"))
	private void afterburner$forgetKinds(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		afterburner$kinds = 0;
		afterburner$changes++;
	}
}
