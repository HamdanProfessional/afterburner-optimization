package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.levelgen.Aquifer;
import org.apache.commons.lang3.mutable.MutableDouble;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Aquifer.NoiseBasedAquifer.class)
public abstract class AquiferScratchMixin {
	@Unique
	private final MutableDouble afterburner$barrier = new MutableDouble(Double.NaN);

	@WrapOperation(method = "computeSubstance", at = @At(value = "NEW", target = "org/apache/commons/lang3/mutable/MutableDouble"))
	private MutableDouble afterburner$reuseHolder(double start, Operation<MutableDouble> original) {
		if (MixinFailures.failed(Features.FAST_AQUIFER)) return original.call(start);
		MutableDouble holder = this.afterburner$barrier;
		holder.setValue(start);
		return holder;
	}
}
