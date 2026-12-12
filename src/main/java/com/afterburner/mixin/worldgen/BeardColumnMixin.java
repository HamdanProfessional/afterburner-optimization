package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Beardifier.class)
public abstract class BeardColumnMixin {
	@Unique
	private static final boolean AFTERBURNER$CHECK = Boolean.getBoolean("afterburner.checkBeard");
	@Unique
	private static final AtomicLong AFTERBURNER$CHECKED = new AtomicLong(), AFTERBURNER$DIFFERENT = new AtomicLong(),
			AFTERBURNER$FAST_NANOS = new AtomicLong(), AFTERBURNER$VANILLA_NANOS = new AtomicLong();
	@Unique
	private static final Logger AFTERBURNER$LOG = LoggerFactory.getLogger("afterburner");

	@Shadow
	@Final
	private List<Beardifier.Rigid> pieces;
	@Shadow
	@Final
	private List<JigsawJunction> junctions;
	@Shadow
	@Final
	private @Nullable BoundingBox affectedBox;

	@Shadow
	private static float getBuryContribution(float dx, float dy, float dz) {
		throw new AssertionError();
	}

	@Shadow
	private static float getBeardContribution(int dx, int dy, int dz, int yToGround) {
		throw new AssertionError();
	}

	@WrapMethod(method = "sampleVolume")
	private void afterburner$columns(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume, Operation<Void> original) {
		if (MixinFailures.failed(Features.FAST_NOISE)) {
			original.call(context, outputBuffer, volume);
			return;
		}
		if (!AFTERBURNER$CHECK) {
			this.afterburner$sample(outputBuffer, volume);
			return;
		}
		DensityBuffer fast = DensityBuffer.createUnpooled(volume.size());
		long t0 = System.nanoTime();
		this.afterburner$sample(fast, volume);
		long t1 = System.nanoTime();
		original.call(context, outputBuffer, volume);
		AFTERBURNER$VANILLA_NANOS.addAndGet(System.nanoTime() - t1);
		AFTERBURNER$FAST_NANOS.addAndGet(t1 - t0);
		long different = 0;
		for (int i = 0; i < volume.size(); i++) {
			if (Float.floatToRawIntBits(fast.get(i)) != Float.floatToRawIntBits(outputBuffer.get(i))) different++;
		}
		long checked = AFTERBURNER$CHECKED.addAndGet(volume.size());
		long total = different == 0 ? AFTERBURNER$DIFFERENT.get() : AFTERBURNER$DIFFERENT.addAndGet(different);
		if (different > 0 || Long.bitCount(checked >> 20) == 1 && checked >> 20 != (checked - volume.size()) >> 20) {
			AFTERBURNER$LOG.info("[Afterburner] Beard check: {} points compared, {} different; {} ms here, {} ms vanilla", checked, total,
					AFTERBURNER$FAST_NANOS.get() / 1_000_000, AFTERBURNER$VANILLA_NANOS.get() / 1_000_000);
		}
	}

	@Unique
	private void afterburner$sample(DensityBuffer outputBuffer, DensityVolume volume) {
		outputBuffer.fill(0.0F);
		BoundingBox affected = this.affectedBox;
		if (affected == null || !volume.intersects(affected)) return;
		int minX = Math.floorDiv(Math.max(0, affected.minX() - volume.minBlockX()), volume.stepBlockX());
		int minY = Math.floorDiv(Math.max(0, affected.minY() - volume.minBlockY()), volume.stepBlockY());
		int minZ = Math.floorDiv(Math.max(0, affected.minZ() - volume.minBlockZ()), volume.stepBlockZ());
		int maxX = Math.min(volume.sizeX() - 1, Math.floorDiv(affected.maxX() - volume.minBlockX(), volume.stepBlockX()));
		int maxY = Math.min(volume.sizeY() - 1, Math.floorDiv(affected.maxY() - volume.minBlockY(), volume.stepBlockY()));
		int maxZ = Math.min(volume.sizeZ() - 1, Math.floorDiv(affected.maxZ() - volume.minBlockZ(), volume.stepBlockZ()));

		Beardifier.Rigid[] rigids = this.pieces.toArray(new Beardifier.Rigid[0]);
		JigsawJunction[] junctionList = this.junctions.toArray(new JigsawJunction[0]);
		Beardifier.Rigid[] near = new Beardifier.Rigid[rigids.length];
		JigsawJunction[] nearJunctions = new JigsawJunction[junctionList.length];
		int[] rigidLo = new int[rigids.length], rigidHi = new int[rigids.length];
		for (int i = 0; i < rigids.length; i++) {
			Beardifier.Rigid rigid = rigids[i];
			BoundingBox box = rigid.box();
			int groundY = box.minY() + rigid.groundLevelDelta();
			switch (rigid.terrainAdjustment()) {
				case BURY, BEARD_THIN, NONE -> {
					rigidLo[i] = groundY - 12;
					rigidHi[i] = groundY + 11;
				}
				case BEARD_BOX -> {
					rigidLo[i] = groundY - 11;
					rigidHi[i] = box.maxY() + 11;
				}
				case ENCAPSULATE -> {
					rigidLo[i] = box.minY() - 11;
					rigidHi[i] = box.maxY() + 11;
				}
			}
		}
		int[] nearLo = new int[rigids.length], nearHi = new int[rigids.length];

		for (int z = minZ; z <= maxZ; z++) {
			int blockZ = volume.blockZ(z);

			for (int x = minX; x <= maxX; x++) {
				int blockX = volume.blockX(x);
				int rigidCount = 0;
				for (int r = 0; r < rigids.length; r++) {
					Beardifier.Rigid rigid = rigids[r];
					TerrainAdjustment adjustment = rigid.terrainAdjustment();
					if (adjustment == TerrainAdjustment.NONE) continue;
					BoundingBox box = rigid.box();
					int dx = Math.max(0, Math.max(box.minX() - blockX, blockX - box.maxX()));
					int dz = Math.max(0, Math.max(box.minZ() - blockZ, blockZ - box.maxZ()));
					int reach = adjustment == TerrainAdjustment.BURY ? 6 : 12;
					if (dx < reach && dz < reach) {
						nearLo[rigidCount] = rigidLo[r];
						nearHi[rigidCount] = rigidHi[r];
						near[rigidCount++] = rigid;
					}
				}
				int junctionCount = 0;
				for (JigsawJunction junction : junctionList) {
					int dx = blockX - junction.getSourceX();
					int dz = blockZ - junction.getSourceZ();
					if (dx >= -12 && dx < 12 && dz >= -12 && dz < 12) nearJunctions[junctionCount++] = junction;
				}
				if (rigidCount == 0 && junctionCount == 0) continue;

				for (int y = minY; y <= maxY; y++) {
					int index = volume.indexUnchecked(x, y, z);
					int blockY = volume.blockY(y);
					float noiseValue = 0.0F;

					for (int i = 0; i < rigidCount; i++) {
						if (blockY < nearLo[i] || blockY > nearHi[i]) continue;
						Beardifier.Rigid rigid = near[i];
						BoundingBox box = rigid.box();
						int groundLevelDelta = rigid.groundLevelDelta();
						int dx = Math.max(0, Math.max(box.minX() - blockX, blockX - box.maxX()));
						int dz = Math.max(0, Math.max(box.minZ() - blockZ, blockZ - box.maxZ()));
						int groundY = box.minY() + groundLevelDelta;
						int dyToGround = blockY - groundY;

						int dy = switch (rigid.terrainAdjustment()) {
							case NONE -> 0;
							case BURY, BEARD_THIN -> dyToGround;
							case BEARD_BOX -> Math.max(0, Math.max(groundY - blockY, blockY - box.maxY()));
							case ENCAPSULATE -> Math.max(0, Math.max(box.minY() - blockY, blockY - box.maxY()));
						};

						noiseValue += switch (rigid.terrainAdjustment()) {
							case NONE -> 0.0F;
							case BURY -> getBuryContribution(dx, dy / 2.0F, dz);
							case BEARD_THIN, BEARD_BOX -> getBeardContribution(dx, dy, dz, dyToGround) * 0.8F;
							case ENCAPSULATE -> getBuryContribution(dx / 2.0F, dy / 2.0F, dz / 2.0F) * 0.8F;
						};
					}

					for (int i = 0; i < junctionCount; i++) {
						JigsawJunction junction = nearJunctions[i];
						int dx = blockX - junction.getSourceX();
						int dy = blockY - junction.getSourceGroundY();
						if (dy < -12 || dy >= 12) continue;
						int dz = blockZ - junction.getSourceZ();
						noiseValue += getBeardContribution(dx, dy, dz, dy) * 0.4F;
					}

					outputBuffer.set(index, noiseValue);
				}
			}
		}
	}
}
