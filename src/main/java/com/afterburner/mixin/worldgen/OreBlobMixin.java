package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.OreBlobs;
import com.afterburner.worldgen.OreSections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BulkSectionAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.BitSet;
import java.util.function.Function;

@Mixin(OreFeature.class)
public abstract class OreBlobMixin extends AbstractOreFeature {
	protected OreBlobMixin() {
		super(null, 0, 0.0F);
	}

	@Inject(method = "doPlace", at = @At("HEAD"), cancellable = true)
	private void afterburner$blobRows(WorldGenLevel level, RandomSource random, double x0, double x1, double z0, double z1, double y0, double y1,
			int xStart, int yStart, int zStart, int sizeXZ, int sizeY, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FAST_ORES)) return;
		cir.setReturnValue(afterburner$place(level, random, x0, x1, z0, z1, y0, y1, xStart, yStart, zStart, sizeXZ, sizeY));
	}

	@Unique
	private boolean afterburner$place(WorldGenLevel level, RandomSource random, double x0, double x1, double z0, double z1, double y0,
			double y1, int xStart, int yStart, int zStart, int sizeXZ, int sizeY) {
		int placed = 0;
		int size = this.size;
		boolean reuse = Features.ALLOC_CUTS.active() && !MixinFailures.failed(Features.ALLOC_CUTS);
		@Nullable OreSections sections = reuse ? OreSections.open(level, sizeXZ * sizeY * sizeXZ, size) : null;
		OreBlobs blobs = OreBlobs.open();
		try {
			@Nullable BitSet tested = sections == null ? new BitSet(sizeXZ * sizeY * sizeXZ) : null;
			BlockPos.MutableBlockPos orePos = new BlockPos.MutableBlockPos();
			double[] data = sections == null ? new double[size * 4] : sections.data();

			for (int i = 0; i < size; i++) {
				float step = (float) i / size;
				double xx = Mth.lerp(step, x0, x1);
				double yy = Mth.lerp(step, y0, y1);
				double zz = Mth.lerp(step, z0, z1);
				double ss = random.nextDouble() * size / 16.0;
				double r = ((Mth.sin((float) Math.PI * step) + 1.0F) * ss + 1.0) / 2.0;
				data[i * 4 + 0] = xx;
				data[i * 4 + 1] = yy;
				data[i * 4 + 2] = zz;
				data[i * 4 + 3] = r;
			}

			for (int i1 = 0; i1 < size - 1; i1++) {
				if (!(data[i1 * 4 + 3] <= 0.0)) {
					for (int i2 = i1 + 1; i2 < size; i2++) {
						if (!(data[i2 * 4 + 3] <= 0.0)) {
							double dx = data[i1 * 4 + 0] - data[i2 * 4 + 0];
							double dy = data[i1 * 4 + 1] - data[i2 * 4 + 1];
							double dz = data[i1 * 4 + 2] - data[i2 * 4 + 2];
							double dr = data[i1 * 4 + 3] - data[i2 * 4 + 3];
							if (dr * dr > dx * dx + dy * dy + dz * dz) {
								if (dr > 0.0) {
									data[i2 * 4 + 3] = -1.0;
								} else {
									data[i1 * 4 + 3] = -1.0;
								}
							}
						}
					}
				}
			}

			@Nullable BulkSectionAccess bulk = sections == null ? new BulkSectionAccess(level) : null;
			try {
				Function<BlockPos, BlockState> getter = sections != null ? sections.getter : bulk::getBlockState;
				for (int i = 0; i < size; i++) {
					double r = data[i * 4 + 3];
					if (!(r < 0.0)) {
						double xx = data[i * 4 + 0];
						double yy = data[i * 4 + 1];
						double zz = data[i * 4 + 2];
						int xMin = Math.max(Mth.floor(xx - r), xStart);
						int yMin = Math.max(Mth.floor(yy - r), yStart);
						int zMin = Math.max(Mth.floor(zz - r), zStart);
						int xMax = Math.max(Mth.floor(xx + r), xMin);
						int yMax = Math.max(Mth.floor(yy + r), yMin);
						int zMax = Math.max(Mth.floor(zz + r), zMin);
						double[] xSquares = blobs.x = OreBlobs.squares(blobs.x, xMin, xMax, xx, r);
						double[] ySquares = blobs.y = OreBlobs.squares(blobs.y, yMin, yMax, yy, r);
						double[] zSquares = blobs.z = OreBlobs.squares(blobs.z, zMin, zMax, zz, r);
						if (OreBlobs.CHECK) OreBlobs.compare(blobs, xx, yy, zz, r, xMin, xMax, yMin, yMax, zMin, zMax);

						for (int x = xMin; x <= xMax; x++) {
							double xSq = xSquares[x - xMin];
							if (xSq < 1.0) {
								for (int y = yMin; y <= yMax; y++) {
									double xySq = xSq + ySquares[y - yMin];
									if (xySq < 1.0 && !level.isOutsideBuildHeight(y)) {
										for (int z = zMin; z <= zMax; z++) {
											if (xySq + zSquares[z - zMin] < 1.0) {
												int bitSetIndex = x - xStart + (y - yStart) * sizeXZ + (z - zStart) * sizeXZ * sizeY;
												boolean seen;
												if (tested != null) {
													seen = tested.get(bitSetIndex);
													if (!seen) tested.set(bitSetIndex);
												} else {
													seen = sections.testAndSet(bitSetIndex);
												}
												if (!seen) {
													orePos.set(x, y, z);
													if (level.ensureCanWrite(orePos)) {
														LevelChunkSection section = sections != null ? sections.getSection(orePos) : bulk.getSection(orePos);
														if (section != null) {
															int sectionRelativeX = SectionPos.sectionRelative(x);
															int sectionRelativeY = SectionPos.sectionRelative(y);
															int sectionRelativeZ = SectionPos.sectionRelative(z);
															BlockState blockState = section.getBlockState(sectionRelativeX, sectionRelativeY, sectionRelativeZ);

															for (BlockReplacement targetState : this.targetStates) {
																if (this.canPlaceOre(blockState, getter, random, targetState, orePos)) {
																	section.setBlockState(sectionRelativeX, sectionRelativeY, sectionRelativeZ, targetState.state(), false);
																	placed++;
																	break;
																}
															}
														}
													}
												}
											}
										}
									}
								}
							}
						}
					}
				}
			} finally {
				if (bulk != null) bulk.close();
			}
		} finally {
			blobs.close();
			if (sections != null) sections.close();
		}
		return placed > 0;
	}
}
