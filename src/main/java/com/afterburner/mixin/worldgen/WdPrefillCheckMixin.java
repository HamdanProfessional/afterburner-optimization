package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.SurfacePrefill;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MaterialSystem.class)
public abstract class WdPrefillCheckMixin {
	@WrapOperation(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/material/rule/RuleEvaluator;tryApply(III)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState afterburner$checkAnswer(RuleEvaluator rule, int blockX, int blockY, int blockZ, Operation<BlockState> original,
			@Local(argsOnly = true) ChunkAccess protoChunk, @Local(name = "old") BlockState old) {
		BlockState answer = original.call(rule, blockX, blockY, blockZ);
		SurfacePrefill.checkAnswer(protoChunk, blockY, old, answer);
		return answer;
	}
}
