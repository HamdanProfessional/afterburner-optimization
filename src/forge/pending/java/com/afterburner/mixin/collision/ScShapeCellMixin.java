package com.afterburner.mixin.collision;

import com.afterburner.collision.ScCell;
import com.afterburner.collision.ScCellData;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.CubeVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.VoxelShape;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(VoxelShape.class)
public abstract class ScShapeCellMixin implements ScCell {
	@Unique
	private static final ScCellData NOT_A_CELL = ScCellData.NONE;
	@Unique
	private volatile ScCellData afterburner$cell;

	@Shadow
	@Final
	protected DiscreteVoxelShape shape;

	@Shadow
	public abstract DoubleList getCoords(Direction.Axis axis);

	@Override
	public ScCellData afterburner$cellData() {
		ScCellData cell = afterburner$cell;
		if (cell == null) afterburner$cell = cell = afterburner$work();
		return cell == NOT_A_CELL ? null : cell;
	}

	@Unique
	private ScCellData afterburner$work() {
		Class<?> type = getClass();
		if (type != ArrayVoxelShape.class && type != CubeVoxelShape.class) return NOT_A_CELL;
		ScCellData data = ScCellData.of(shape, getCoords(Direction.Axis.X), getCoords(Direction.Axis.Y), getCoords(Direction.Axis.Z));
		return data == null ? NOT_A_CELL : data;
	}
}
