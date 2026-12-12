package com.afterburner.mixin.redstone;

import com.afterburner.redstone.RsSectionVersion;
import com.afterburner.redstone.RsWireMemo;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.atomic.AtomicInteger;

@Mixin(LevelChunkSection.class)
public abstract class RsSectionVersionMixin implements RsSectionVersion {
	@Unique
	private static final AtomicInteger afterburner$NEXT = new AtomicInteger();
	@Unique
	private int afterburner$uid = afterburner$NEXT.incrementAndGet();
	@Unique
	private int afterburner$count;
	@Unique
	private long afterburner$log0, afterburner$log1, afterburner$log2, afterburner$log3;

	@ModifyReturnValue(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private BlockState afterburner$changed(BlockState previous, @Local(argsOnly = true) BlockState state, @Local(argsOnly = true, ordinal = 0) int x,
			@Local(argsOnly = true, ordinal = 1) int y, @Local(argsOnly = true, ordinal = 2) int z) {
		if (previous != state) {
			int n = this.afterburner$count;
			long place = (x & 15) | (y & 15) << 4 | (z & 15) << 8;
			int shift = (n & 3) << 4;
			long keep = ~(0xFFFFL << shift);
			switch ((n >> 2) & 3) {
				case 0 -> this.afterburner$log0 = this.afterburner$log0 & keep | place << shift;
				case 1 -> this.afterburner$log1 = this.afterburner$log1 & keep | place << shift;
				case 2 -> this.afterburner$log2 = this.afterburner$log2 & keep | place << shift;
				default -> this.afterburner$log3 = this.afterburner$log3 & keep | place << shift;
			}
			this.afterburner$count = n + 1;
		}
		return previous;
	}

	@Override
	public int afterburner$uid() {
		return this.afterburner$uid;
	}

	@Override
	public int afterburner$count() {
		return this.afterburner$count;
	}

	@Override
	public int afterburner$changedNear(int since, int cx, int cy, int cz, int reads) {
		int count = this.afterburner$count;
		int missed = count - since;
		if (missed < 0 || missed > LOG) return 1;
		int result = 0;
		for (int n = since; n != count; n++) {
			long word = switch ((n >> 2) & 3) {
				case 0 -> this.afterburner$log0;
				case 1 -> this.afterburner$log1;
				case 2 -> this.afterburner$log2;
				default -> this.afterburner$log3;
			};
			int place = (int) (word >>> ((n & 3) << 4)) & 0xFFF;
			int dx = (place & 15) - cx, dy = (place >> 4 & 15) - cy, dz = (place >> 8) - cz;
			if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) <= 2 && (RsWireMemo.BIT[(dx + 2) * 25 + (dy + 2) * 5 + dz + 2] & reads) != 0) {
				if ((dx | dy | dz) != 0) return 1;
				result = 2;
			}
		}
		return result;
	}
}
