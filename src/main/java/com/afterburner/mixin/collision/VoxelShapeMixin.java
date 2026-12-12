package com.afterburner.mixin.collision;

import com.afterburner.collision.BoxShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(VoxelShape.class)
public abstract class VoxelShapeMixin implements BoxShape {
	@Unique
	private byte afterburner$box;

	@Shadow
	@Final
	protected DiscreteVoxelShape shape;

	@Override
	public DiscreteVoxelShape afterburner$shape() {
		return shape;
	}

	@Override
	public boolean afterburner$isBox() {
		byte box = afterburner$box;
		if (box == 0) afterburner$box = box = (byte) (((VoxelShape) (Object) this).toAabbs().size() == 1 ? 1 : 2);
		return box == 1;
	}
}
