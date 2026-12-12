package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class MobTicksEntityMixin {
	@WrapOperation(method = "applyEffectsFromBlocks(Ljava/util/List;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isInRain()Z"))
	private boolean afterburner$rainOnFire(Entity self, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.FAST_MOB_TICKS)) return original.call(self);
		return self.getRemainingFireTicks() > 0 && original.call(self);
	}
}
