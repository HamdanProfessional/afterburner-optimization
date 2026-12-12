package com.afterburner.mixin.entity;

import com.afterburner.entity.SectionCounts;
import com.afterburner.world.SectionKinds;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Entity.class)
public abstract class WetCheckMixin {
	@Unique
	private boolean ab$nothingBurningNear;

	@Redirect(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;isWet()Z"), require = 0)
	private boolean ab$wet(Entity self) {
		ab$nothingBurningNear = false;
		if (SectionCounts.plainWetChecks(self.getClass()) && !self.isBurning()
				&& SectionKinds.noneInBox(self.world, self.getEntityBoundingBox().shrink(0.001D), SectionKinds.BURN)) {
			ab$nothingBurningNear = true;
			return false;
		}
		return self.isWet();
	}

	@Redirect(method = "move", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;isFlammableWithin(Lnet/minecraft/util/math/AxisAlignedBB;)Z"), require = 0)
	private boolean ab$burningNear(World world, AxisAlignedBB box) {
		if (ab$nothingBurningNear) {
			ab$nothingBurningNear = false;
			return false;
		}
		return world.isFlammableWithin(box);
	}
}
