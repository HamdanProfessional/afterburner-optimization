package com.afterburner.mixin.entity;

import com.afterburner.entity.FluidMemo;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Entity.class)
public abstract class FluidMemoMixin implements FluidMemo.Holder {
	@Unique
	private FluidMemo ab$fluidMemo;

	@Override
	public FluidMemo ab$fluidMemo() {
		return ab$fluidMemo;
	}

	@Override
	public void ab$setFluidMemo(FluidMemo memo) {
		ab$fluidMemo = memo;
	}

	@Redirect(method = "handleWaterMovement", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;handleMaterialAcceleration(Lnet/minecraft/util/math/AxisAlignedBB;Lnet/minecraft/block/material/Material;Lnet/minecraft/entity/Entity;)Z"),
			require = 0)
	private boolean ab$water(World world, AxisAlignedBB box, Material material, Entity entity) {
		if (material.isLiquid() && FluidMemo.none((Entity) (Object) this, world, box)) return false;
		return world.handleMaterialAcceleration(box, material, entity);
	}

	@Redirect(method = "isInLava", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;isMaterialInBB(Lnet/minecraft/util/math/AxisAlignedBB;Lnet/minecraft/block/material/Material;)Z"), require = 0)
	private boolean ab$lava(World world, AxisAlignedBB box, Material material) {
		if (material.isLiquid() && FluidMemo.none((Entity) (Object) this, world, box)) return false;
		return world.isMaterialInBB(box, material);
	}
}
