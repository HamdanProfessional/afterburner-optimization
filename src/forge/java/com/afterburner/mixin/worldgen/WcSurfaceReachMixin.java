package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.SurfaceReach;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SurfaceSystem.class)
public abstract class WcSurfaceReachMixin {
	@WrapOperation(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$RuleSource;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
	private Object afterburner$pruneRule(SurfaceRules.RuleSource rule, Object context, Operation<Object> original,
			@Local(argsOnly = true) ChunkAccess chunk, @Local(argsOnly = true) WorldGenerationContext generation) {
		if (!MixinFailures.failed(Features.SURFACE_REACH) && context instanceof SurfaceRules.Context surfaceContext) {
			SurfaceRules.SurfaceRule pruned = SurfaceReach.compile(rule, surfaceContext, chunk.getMinBuildHeight(), chunk.getHeight(), generation);
			if (pruned != null) return pruned;
		}
		return original.call(rule, context);
	}
}
