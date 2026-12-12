package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.OreBandGetter;
import com.afterburner.worldgen.OreBands;
import com.afterburner.worldgen.OreVeinShare;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mixin(MaterialRuleContext.class)
public abstract class OreVeinShareMixin {
	@Shadow
	@Final
	private DensitySamplerSet densitySamplers;
	@Shadow
	@Final
	private DensityVolume expectedVolume;
	@Unique
	private final Map<DensitySampler.Bound, MaterialRules.DensityGetter> afterburner$filled = new HashMap<>(4);
	@Unique
	private final List<OreBands.Band> afterburner$bands = new ArrayList<>(2);

	@WrapMethod(method = "getDensitiesInChunk")
	private MaterialRules.DensityGetter afterburner$fillOnce(DensityFunction function, boolean prefill, Operation<MaterialRules.DensityGetter> original) {
		if (MixinFailures.failed(Features.FAST_ORES)) return original.call(function, prefill);
		if (!prefill) return original.call(function, false);
		DensitySampler.Bound sampler = densitySamplers.get(function);
		MaterialRules.DensityGetter filled = afterburner$filled.get(sampler);
		if (filled == null) {
			if (!OreVeinShare.BAND) {
				afterburner$filled.put(sampler, filled = original.call(function, true));
				return filled;
			}
			OreBands.Band band = OreBands.of(function);
			if (band != null) afterburner$bands.add(band);
			MaterialRuleContext context = (MaterialRuleContext) (Object) this;
			afterburner$filled.put(sampler, filled = new OreBandGetter(context, sampler, expectedVolume, band, afterburner$bands));
			if (!OreVeinShare.CHECK) return filled;
			MaterialRules.DensityGetter banded = filled, vanilla = original.call(function, true);
			return () -> OreVeinShare.compare(banded.get(), vanilla.get());
		}
		if (!OreVeinShare.CHECK) return filled;
		OreVeinShare.shared();
		MaterialRules.DensityGetter shared = filled, vanilla = original.call(function, true);
		return () -> OreVeinShare.compare(shared.get(), vanilla.get());
	}
}
