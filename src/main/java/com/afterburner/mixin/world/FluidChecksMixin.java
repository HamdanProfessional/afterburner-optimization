package com.afterburner.mixin.world;

import com.afterburner.world.SectionKinds;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class FluidChecksMixin {
	@Inject(method = "handleMaterialAcceleration", at = @At("HEAD"), cancellable = true)
	private void ab$noWater(AxisAlignedBB box, Material material, Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (material.isLiquid() && ab$none(box, SectionKinds.FLUID)) cir.setReturnValue(false);
	}

	@Inject(method = "isMaterialInBB", at = @At("HEAD"), cancellable = true)
	private void ab$noMaterial(AxisAlignedBB box, Material material, CallbackInfoReturnable<Boolean> cir) {
		if (material.isLiquid() && ab$none(box, SectionKinds.FLUID)) cir.setReturnValue(false);
	}

	@Inject(method = "containsAnyLiquid", at = @At("HEAD"), cancellable = true)
	private void ab$noLiquid(AxisAlignedBB box, CallbackInfoReturnable<Boolean> cir) {
		if (ab$none(box, SectionKinds.FLUID)) cir.setReturnValue(false);
	}

	@Inject(method = "isFlammableWithin", at = @At("HEAD"), cancellable = true)
	private void ab$noFire(AxisAlignedBB box, CallbackInfoReturnable<Boolean> cir) {
		if (ab$none(box, SectionKinds.BURN)) cir.setReturnValue(false);
	}

	@Unique
	private boolean ab$none(AxisAlignedBB box, int kind) {
		return SectionKinds.noneInBox((World) (Object) this, box, kind);
	}
}
