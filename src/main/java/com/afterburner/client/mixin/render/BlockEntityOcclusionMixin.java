package com.afterburner.client.mixin.render;

import com.afterburner.client.render.OccludedObject;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockEntity.class)
public class BlockEntityOcclusionMixin implements OccludedObject {
	@Unique
	private long afterburner$hiddenAt = -1;
	@Unique
	private float afterburner$allowed;
	@Unique
	private double afterburner$hiddenX, afterburner$hiddenY, afterburner$hiddenZ;

	@Override
	public long afterburner$hiddenAt() {
		return afterburner$hiddenAt;
	}

	@Override
	public float afterburner$allowed() {
		return afterburner$allowed;
	}

	@Override
	public double afterburner$movedSq(double x, double y, double z) {
		double dx = x - afterburner$hiddenX, dy = y - afterburner$hiddenY, dz = z - afterburner$hiddenZ;
		return dx * dx + dy * dy + dz * dz;
	}

	@Override
	public void afterburner$setHiddenAt(long frame, float allowed, double x, double y, double z) {
		afterburner$hiddenAt = frame;
		afterburner$allowed = allowed;
		afterburner$hiddenX = x;
		afterburner$hiddenY = y;
		afterburner$hiddenZ = z;
	}
}
