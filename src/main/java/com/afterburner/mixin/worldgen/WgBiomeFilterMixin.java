package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.BiomeArea;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeFilter.class)
public abstract class WgBiomeFilterMixin {
	@Inject(method = "shouldPlace", at = @At("HEAD"), cancellable = true)
	private void afterburner$wholeArea(PlacementContext context, RandomSource random, BlockPos origin, CallbackInfoReturnable<Boolean> cir) {
		if (BiomeArea.CHECK) {
			BiomeArea.check(context, origin);
		} else if (BiomeArea.passes(context, origin)) {
			cir.setReturnValue(true);
		}
	}
}
