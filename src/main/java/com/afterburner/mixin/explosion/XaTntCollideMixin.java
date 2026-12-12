package com.afterburner.mixin.explosion;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.explosion.RestingTnt;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class XaTntCollideMixin {
	@WrapOperation(method = "move", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 afterburner$tntCollide(Entity entity, Vec3 delta, Operation<Vec3> original) {
		if (!(entity instanceof PrimedTnt tnt) || MixinFailures.failed(Features.RESTING_TNT)) return original.call(entity, delta);
		return RestingTnt.collide(tnt, delta, d -> original.call(entity, d));
	}
}
