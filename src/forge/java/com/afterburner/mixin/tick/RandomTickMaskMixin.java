package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.RandomTickMasks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
public abstract class RandomTickMaskMixin {
	@Unique
	private long afterburner$buildTime = Long.MIN_VALUE;
	@Unique
	private int afterburner$builds;

	@WrapOperation(method = "tickChunk",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;isRandomlyTicking()Z"))
	private boolean afterburner$maskedTicks(LevelChunkSection section, Operation<Boolean> original, @Local(argsOnly = true) LevelChunk chunk,
			@Local(argsOnly = true) int tickSpeed, @Local LevelChunkSection[] sections, @Local(ordinal = 3) int sectionIndex) {
		boolean ticking = original.call(section);
		if (!ticking || MixinFailures.failed(Features.FAST_CHUNK_TICKS)) return ticking;
		if (sectionIndex < 0 || sectionIndex >= sections.length || sections[sectionIndex] != section) {
			RandomTickMasks.misplaced();
			return true;
		}
		RandomTickMasks.Masked masked = (RandomTickMasks.Masked) section;
		long[] mask = masked.afterburner$tickMask();
		if (mask == null) {
			long time = ((ServerLevel) (Object) this).getGameTime();
			if (time != afterburner$buildTime) {
				afterburner$buildTime = time;
				afterburner$builds = 0;
			}
			if (afterburner$builds >= RandomTickMasks.BUILDS_PER_TICK) return true;
			afterburner$builds++;
			masked.afterburner$setTickMask(mask = RandomTickMasks.build(section));
		}
		RandomTickMasks.tick((ServerLevel) (Object) this, chunk, section, sectionIndex, tickSpeed, mask);
		return false;
	}
}
