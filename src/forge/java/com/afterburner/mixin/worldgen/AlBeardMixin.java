package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.AllocCheck;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;

@Mixin(Beardifier.class)
public abstract class AlBeardMixin {
	@Shadow
	@Final
	private List<Beardifier.Rigid> pieces;
	@Shadow
	@Final
	private List<JigsawJunction> junctions;

	@Shadow
	private static float getBuryContribution(float dx, float dy, float dz) {
		throw new AssertionError();
	}

	@Shadow
	private static float getBeardContribution(int dx, int dy, int dz, int yToGround) {
		throw new AssertionError();
	}

	@Overwrite
	private float sampleValueUnchecked(int blockX, int blockY, int blockZ) {
		float noiseValue = 0.0F;
		List<Beardifier.Rigid> pieces = this.pieces;
		for (int p = 0, n = pieces.size(); p < n; p++) {
			noiseValue += afterburner$piece(pieces.get(p), blockX, blockY, blockZ);
		}
		List<JigsawJunction> junctions = this.junctions;
		for (int j = 0, n = junctions.size(); j < n; j++) {
			JigsawJunction junction = junctions.get(j);
			int dx = blockX - junction.getSourceX();
			int dy = blockY - junction.getSourceGroundY();
			int dz = blockZ - junction.getSourceZ();
			noiseValue += getBeardContribution(dx, dy, dz, dy) * 0.4F;
		}
		if (AllocCheck.CHECK) {
			float plain = afterburner$plain(blockX, blockY, blockZ);
			AllocCheck.note(AllocCheck.BEARD, Float.floatToRawIntBits(plain) == Float.floatToRawIntBits(noiseValue), blockX + " " + blockY + " " + blockZ + ": " + noiseValue + " vs " + plain);
		}
		return noiseValue;
	}

	@Unique
	private static float afterburner$piece(Beardifier.Rigid rigid, int blockX, int blockY, int blockZ) {
		BoundingBox box = rigid.box();
		int groundLevelDelta = rigid.groundLevelDelta();
		int dx = Math.max(0, Math.max(box.minX() - blockX, blockX - box.maxX()));
		int dz = Math.max(0, Math.max(box.minZ() - blockZ, blockZ - box.maxZ()));
		int groundY = box.minY() + groundLevelDelta;
		int dyToGround = blockY - groundY;
		TerrainAdjustment adjustment = rigid.terrainAdjustment();
		if (adjustment == TerrainAdjustment.BURY) {
			return getBuryContribution(dx, dyToGround / 2.0F, dz);
		}
		if (adjustment == TerrainAdjustment.BEARD_THIN) {
			return getBeardContribution(dx, dyToGround, dz, dyToGround) * 0.8F;
		}
		if (adjustment == TerrainAdjustment.BEARD_BOX) {
			int dy = Math.max(0, Math.max(groundY - blockY, blockY - box.maxY()));
			return getBeardContribution(dx, dy, dz, dyToGround) * 0.8F;
		}
		if (adjustment == TerrainAdjustment.ENCAPSULATE) {
			int dy = Math.max(0, Math.max(box.minY() - blockY, blockY - box.maxY()));
			return getBuryContribution(dx / 2.0F, dy / 2.0F, dz / 2.0F) * 0.8F;
		}
		return 0.0F;
	}

	@Unique
	private float afterburner$plain(int blockX, int blockY, int blockZ) {
		float noiseValue = 0.0F;
		for (Beardifier.Rigid rigid : this.pieces) {
			BoundingBox box = rigid.box();
			int groundLevelDelta = rigid.groundLevelDelta();
			int dx = Math.max(0, Math.max(box.minX() - blockX, blockX - box.maxX()));
			int dz = Math.max(0, Math.max(box.minZ() - blockZ, blockZ - box.maxZ()));
			int groundY = box.minY() + groundLevelDelta;
			int dyToGround = blockY - groundY;
			TerrainAdjustment adjustment = rigid.terrainAdjustment();
			int dy = adjustment == TerrainAdjustment.NONE ? 0
					: adjustment == TerrainAdjustment.BURY || adjustment == TerrainAdjustment.BEARD_THIN ? dyToGround
					: adjustment == TerrainAdjustment.BEARD_BOX ? Math.max(0, Math.max(groundY - blockY, blockY - box.maxY()))
					: Math.max(0, Math.max(box.minY() - blockY, blockY - box.maxY()));
			noiseValue += adjustment == TerrainAdjustment.NONE ? 0.0F
					: adjustment == TerrainAdjustment.BURY ? getBuryContribution(dx, dy / 2.0F, dz)
					: adjustment == TerrainAdjustment.BEARD_THIN || adjustment == TerrainAdjustment.BEARD_BOX ? getBeardContribution(dx, dy, dz, dyToGround) * 0.8F
					: getBuryContribution(dx / 2.0F, dy / 2.0F, dz / 2.0F) * 0.8F;
		}
		for (JigsawJunction junction : this.junctions) {
			int dx = blockX - junction.getSourceX();
			int dy = blockY - junction.getSourceGroundY();
			int dz = blockZ - junction.getSourceZ();
			noiseValue += getBeardContribution(dx, dy, dz, dy) * 0.4F;
		}
		return noiseValue;
	}
}
