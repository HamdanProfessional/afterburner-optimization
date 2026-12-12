package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.PlainRandoms;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
public abstract class PlainRandomLevelMixin {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;create()Lnet/minecraft/util/RandomSource;"))
	private RandomSource afterburner$plainRandom(Operation<RandomSource> original) {
		return MixinFailures.failed(Features.PLAIN_RANDOM) ? original.call() : PlainRandoms.create();
	}
}
