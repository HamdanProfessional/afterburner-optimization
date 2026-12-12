package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.RandomTickMasks;
import com.afterburner.tick.TickingSections;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunkSection.class)
public abstract class RandomTickSectionMixin implements TickingSections.Owned, RandomTickMasks.Masked {
	@Unique
	private LevelChunkSection @Nullable [] afterburner$ticking;
	@Unique
	private int afterburner$index;
	@Unique
	private @Nullable LevelChunkSection afterburner$quiet;
	@Unique
	private long @Nullable [] afterburner$tickMask;

	@Shadow
	public abstract boolean isRandomlyTicking();

	@Override
	public void afterburner$own(LevelChunkSection[] ticking, int index, LevelChunkSection quiet) {
		afterburner$ticking = ticking;
		afterburner$index = index;
		afterburner$quiet = quiet;
		afterburner$update(ticking);
	}

	@ModifyReturnValue(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
			at = @At("RETURN"))
	private BlockState afterburner$changed(BlockState previous, @Local(argsOnly = true) BlockState state, @Local(argsOnly = true, ordinal = 0) int x,
			@Local(argsOnly = true, ordinal = 1) int y, @Local(argsOnly = true, ordinal = 2) int z) {
		long[] mask = afterburner$tickMask;
		if (mask != null) RandomTickMasks.set(mask, RandomTickMasks.index(x, y, z), RandomTickMasks.ticks(state));
		if (MixinFailures.failed(Features.FAST_CHUNK_TICKS)) return previous;
		LevelChunkSection[] ticking = afterburner$ticking;
		if (ticking != null) afterburner$update(ticking);
		return previous;
	}

	@Inject(method = "recalcBlockCounts", at = @At("TAIL"))
	private void afterburner$recounted(CallbackInfo ci) {
		afterburner$tickMask = null;
		if (MixinFailures.failed(Features.FAST_CHUNK_TICKS)) return;
		LevelChunkSection[] ticking = afterburner$ticking;
		if (ticking != null) afterburner$update(ticking);
	}

	@Override
	public long @Nullable [] afterburner$tickMask() {
		return afterburner$tickMask;
	}

	@Override
	public void afterburner$setTickMask(long @Nullable [] mask) {
		afterburner$tickMask = mask;
	}

	@Unique
	private void afterburner$update(LevelChunkSection[] ticking) {
		ticking[afterburner$index] = isRandomlyTicking() ? (LevelChunkSection) (Object) this : afterburner$quiet;
	}
}
