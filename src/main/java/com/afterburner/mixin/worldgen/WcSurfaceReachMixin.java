package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.SurfaceReach;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Set;

@Mixin(MaterialSystem.class)
public abstract class WcSurfaceReachMixin {
	@WrapOperation(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/material/rule/MaterialRule;compile(Lnet/minecraft/world/level/levelgen/material/MaterialRuleContext;)Lnet/minecraft/world/level/levelgen/material/rule/RuleEvaluator;"))
	private RuleEvaluator afterburner$pruneRule(MaterialRule rule, MaterialRuleContext context, Operation<RuleEvaluator> original,
			@Local(argsOnly = true) ChunkAccess protoChunk, @Local(argsOnly = true) WorldGenerationContext generation,
			@Local(argsOnly = true) Set<Holder<Biome>> possibleBiomes) {
		if (!MixinFailures.failed(Features.SURFACE_REACH)) {
			RuleEvaluator pruned = SurfaceReach.compile(rule, context, protoChunk.getMinY(), protoChunk.getMaxY(), generation, possibleBiomes);
			if (pruned != null) return pruned;
		}
		return original.call(rule, context);
	}
}
