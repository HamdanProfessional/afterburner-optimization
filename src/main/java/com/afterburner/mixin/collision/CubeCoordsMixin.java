package com.afterburner.mixin.collision;

import com.afterburner.collision.BoxShape;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.CubePointRange;
import net.minecraft.world.phys.shapes.CubeVoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;

@Mixin(CubeVoxelShape.class)
public abstract class CubeCoordsMixin {
	@Unique
	private static final DoubleList[] AFTERBURNER$BY_SIZE = new DoubleList[33];

	@Overwrite
	public DoubleList getCoords(Direction.Axis axis) {
		int size = ((BoxShape) this).afterburner$shape().getSize(axis);
		if (size >= AFTERBURNER$BY_SIZE.length) return new CubePointRange(size);
		DoubleList list = AFTERBURNER$BY_SIZE[size];
		if (list == null) AFTERBURNER$BY_SIZE[size] = list = new CubePointRange(size);
		return list;
	}
}
