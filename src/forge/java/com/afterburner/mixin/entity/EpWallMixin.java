package com.afterburner.mixin.entity;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.entity.EpChecks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Entity.class)
public abstract class EpWallMixin {
	@Shadow
	public boolean noPhysics;
	@Shadow
	private EntityDimensions dimensions;

	@WrapMethod(method = "isInWall")
	private boolean afterburner$inWall(Operation<Boolean> original) {
		if (MixinFailures.failed(Features.ENTITY_CHECKS) || this.noPhysics) return original.call();
		Entity self = (Entity) (Object) this;
		boolean mine = EpChecks.inWall(self, this.dimensions);
		if (EpChecks.CHECK) {
			boolean vanilla = original.call();
			EpChecks.wallResult(mine, vanilla, self);
			return vanilla;
		}
		return mine;
	}
}
