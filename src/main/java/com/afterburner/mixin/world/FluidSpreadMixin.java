package com.afterburner.mixin.world;

import com.afterburner.Checks;
import com.afterburner.DevCounters;
import com.afterburner.Features;
import com.afterburner.entity.SectionCounts;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Set;
import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(BlockDynamicLiquid.class)
public abstract class FluidSpreadMixin {
	@Unique
	private static final boolean ab$ENABLED = Features.FAST_FLUIDS.enabled();
	@Unique
	private static final int ab$SIZE = 512;

	@Unique
	private long[] ab$blockKeys;
	@Unique
	private IBlockState[] ab$blocks;
	@Unique
	private int[] ab$blockMarks;
	@Unique
	private long[] ab$stepKeys;
	@Unique
	private int[] ab$steps;
	@Unique
	private int[] ab$stepMarks;
	@Unique
	private int ab$spread;
	@Unique
	private Thread ab$owner;
	@Unique
	private long ab$started;

	@Shadow
	private int getSlopeDistance(World world, BlockPos pos, int distance, EnumFacing from) {
		throw new AssertionError();
	}

	@ModifyVariable(method = "getPossibleFlowDirections", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private BlockPos ab$spreadStart(BlockPos pos) {
		if (DevCounters.ON) ab$started = System.nanoTime();
		if (!ab$ENABLED) return pos;
		if (ab$blockKeys == null) {
			ab$blockKeys = new long[ab$SIZE];
			ab$blocks = new IBlockState[ab$SIZE];
			ab$blockMarks = new int[ab$SIZE];
			ab$stepKeys = new long[ab$SIZE];
			ab$steps = new int[ab$SIZE];
			ab$stepMarks = new int[ab$SIZE];
		}
		ab$forget();
		ab$owner = Thread.currentThread();
		return pos;
	}

	@ModifyReturnValue(method = "getPossibleFlowDirections", at = @At("RETURN"), require = 0)
	private Set<EnumFacing> ab$spreadEnd(Set<EnumFacing> directions) {
		ab$owner = null;
		if (DevCounters.ON) {
			DevCounters.FLUID_SPREADS.increment();
			DevCounters.FLUID_NANOS.add(System.nanoTime() - ab$started);
		}
		return directions;
	}

	@Unique
	private void ab$forget() {
		if (++ab$spread == 0) {
			java.util.Arrays.fill(ab$blockMarks, 0);
			java.util.Arrays.fill(ab$stepMarks, 0);
			ab$spread = 1;
		}
	}

	@Unique
	private static int ab$slot(long key, int salt) {
		return (int) (key ^ key >>> 29 ^ key >>> 47) * 0x9E3779B9 + salt * 0x632BE5AB >>> 32 - 9;
	}

	@Redirect(method = {"getPossibleFlowDirections", "getSlopeDistance"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/block/BlockDynamicLiquid;getSlopeDistance(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;ILnet/minecraft/util/EnumFacing;)I"),
			require = 0)
	private int ab$step(BlockDynamicLiquid self, World world, BlockPos pos, int distance, EnumFacing from) {
		if (ab$owner != Thread.currentThread()) return getSlopeDistance(world, pos, distance, from);
		long key = pos.toLong();
		int what = distance << 3 | from.ordinal();
		int slot = ab$slot(key, what);
		int spread = ab$spread;
		for (int i = 0; i < ab$SIZE; i++, slot = slot + 1 & ab$SIZE - 1) {
			if (ab$stepMarks[slot] != spread) break;
			if (ab$stepKeys[slot] == key && (ab$steps[slot] & 0xFF) == what) {
				int kept = ab$steps[slot] >> 8;
				if (Checks.FLUIDS.on) {
					int fresh = getSlopeDistance(world, pos, distance, from);
					Checks.FLUIDS.count(fresh == kept, "slope from " + pos + " at " + distance + " " + from + ": kept " + kept + ", game " + fresh);
				}
				return kept;
			}
		}
		int answer = getSlopeDistance(world, pos, distance, from);
		if (ab$spread == spread && ab$owner == Thread.currentThread()) {
			slot = ab$slot(key, what);
			for (int i = 0; i < ab$SIZE; i++, slot = slot + 1 & ab$SIZE - 1) {
				if (ab$stepMarks[slot] != spread) {
					ab$stepKeys[slot] = key;
					ab$steps[slot] = answer << 8 | what;
					ab$stepMarks[slot] = spread;
					break;
				}
			}
		}
		return answer;
	}

	@Redirect(method = {"getPossibleFlowDirections", "getSlopeDistance"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/state/IBlockState;"), require = 0)
	private IBlockState ab$read(World world, BlockPos pos) {
		int y = pos.getY();
		if (ab$owner != Thread.currentThread() || y < 0 || y >= 256 || !SectionCounts.plainWorld(world)) return world.getBlockState(pos);
		long key = pos.toLong();
		int slot = ab$slot(key, 0);
		for (int i = 0; i < ab$SIZE; i++, slot = slot + 1 & ab$SIZE - 1) {
			if (ab$blockMarks[slot] != ab$spread) break;
			if (ab$blockKeys[slot] == key) {
				IBlockState kept = ab$blocks[slot];
				if (Checks.FLUIDS.on) {
					IBlockState fresh = world.getBlockState(pos);
					Checks.FLUIDS.count(fresh == kept, "block at " + pos + ": kept " + kept + ", game " + fresh);
				}
				return kept;
			}
		}
		Chunk chunk = world.getChunkProvider().getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
		if (chunk == null) {
			IBlockState state = world.getBlockState(pos);
			ab$forget();
			return state;
		}
		IBlockState state = chunk.getBlockState(pos);
		if (ab$blockMarks[slot] != ab$spread) {
			ab$blockKeys[slot] = key;
			ab$blocks[slot] = state;
			ab$blockMarks[slot] = ab$spread;
		}
		return state;
	}
}
