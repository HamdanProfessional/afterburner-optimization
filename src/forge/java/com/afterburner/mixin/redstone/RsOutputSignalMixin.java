package com.afterburner.mixin.redstone;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.redstone.OutputSignalListeners;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.atomic.AtomicLong;

@Mixin(Level.class)
public abstract class RsOutputSignalMixin {
	@Unique
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkRsOutput");
	@Unique
	private static final AtomicLong SKIPPED = new AtomicLong();
	@Unique
	private static final AtomicLong WRONG = new AtomicLong();
	@Unique
	private static final AtomicLong OURS_NANOS = new AtomicLong();
	@Unique
	private static final AtomicLong VANILLA_NANOS = new AtomicLong();

	@Unique
	private int afterburner$turn;

	@Inject(method = "updateNeighbourForOutputSignal", at = @At("HEAD"), cancellable = true)
	private void afterburner$noComparatorNear(BlockPos pos, Block changedBlock, CallbackInfo ci) {
		if (MixinFailures.failed(Features.OUTPUT_SIGNAL_SKIP)) return;
		int x = pos.getX() & 15, z = pos.getZ() & 15;
		int y = pos.getY() & 15;
		if (x < 2 || x > 13 || z < 2 || z > 13 || y < 2 || y > 13) return;
		Level self = (Level) (Object) this;
		if (self.isOutsideBuildHeight(pos)) return;
		if (!CHECK) {
			if (afterburner$noComparator(self, pos)) ci.cancel();
			return;
		}
		boolean vanillaFirst = (this.afterburner$turn++ & 1) == 1;
		long t0 = System.nanoTime();
		boolean skip, found;
		long oursNanos, vanillaNanos;
		if (vanillaFirst) {
			found = afterburner$vanillaFinds(self, pos);
			long t1 = System.nanoTime();
			skip = afterburner$noComparator(self, pos);
			oursNanos = System.nanoTime() - t1;
			vanillaNanos = t1 - t0;
		} else {
			skip = afterburner$noComparator(self, pos);
			long t1 = System.nanoTime();
			found = afterburner$vanillaFinds(self, pos);
			oursNanos = t1 - t0;
			vanillaNanos = System.nanoTime() - t1;
		}
		if (!skip) return;
		SKIPPED.incrementAndGet();
		OURS_NANOS.addAndGet(oursNanos);
		VANILLA_NANOS.addAndGet(vanillaNanos);
		if (found && WRONG.incrementAndGet() <= 20) Afterburner.LOGGER.error("Output signal skip missed a comparator near {}", pos);
		if (SKIPPED.get() % 1000 == 0) Afterburner.LOGGER.info("Output signal skip check: {} skipped, {} wrong; ns per skip: ours {}, vanilla loop {}", SKIPPED.get(), WRONG.get(), OURS_NANOS.get() / SKIPPED.get(), VANILLA_NANOS.get() / SKIPPED.get());
		ci.cancel();
	}

	@Unique
	private static boolean afterburner$noComparator(Level self, BlockPos pos) {
		ChunkAccess chunk = self.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
		if (chunk == null) return false;
		LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
		return !section.maybeHas(state -> state.is(Blocks.COMPARATOR) || OutputSignalListeners.listens(state));
	}

	@Unique
	private static boolean afterburner$vanillaFinds(Level self, BlockPos pos) {
		boolean found = false;
		for (Direction direction : Direction.values()) {
			BlockPos relativePos = pos.relative(direction);
			if (self.hasChunkAt(relativePos)) {
				BlockState state = self.getBlockState(relativePos);
				if (state.is(Blocks.COMPARATOR) || OutputSignalListeners.listens(state)) found = true;
				if (state.isRedstoneConductor(self, relativePos)) {
					relativePos = relativePos.relative(direction);
					state = self.getBlockState(relativePos);
					if (state.is(Blocks.COMPARATOR) || OutputSignalListeners.listens(state)) found = true;
				}
			}
		}
		return found;
	}
}
