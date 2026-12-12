package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.PlainRandoms;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class PlainRandomEntityMixin {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;create()Lnet/minecraft/util/RandomSource;"))
	private RandomSource afterburner$plainRandom(Operation<RandomSource> original) {
		return MixinFailures.failed(Features.PLAIN_RANDOM) ? original.call() : PlainRandoms.create();
	}
}
