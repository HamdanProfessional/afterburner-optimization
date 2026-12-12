package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.SurfacePrefill;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MaterialSystem.class)
public abstract class WdPrefillSurfaceMixin {
	@Inject(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/material/rule/MaterialRule;compile(Lnet/minecraft/world/level/levelgen/material/MaterialRuleContext;)Lnet/minecraft/world/level/levelgen/material/rule/RuleEvaluator;"))
	private void afterburner$checkRuleTree(CallbackInfo ci, @Local(argsOnly = true) ChunkAccess protoChunk, @Local(argsOnly = true) MaterialRule ruleSource) {
		SurfacePrefill.beforeSurface(protoChunk, ruleSource);
	}

	@Inject(method = "buildSurface", at = @At("TAIL"))
	private void afterburner$surfaceDone(CallbackInfo ci, @Local(argsOnly = true) ChunkAccess protoChunk) {
		SurfacePrefill.afterSurface(protoChunk);
	}

	@ModifyExpressionValue(method = "erodedBadlandsExtension", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;is(Ljava/lang/Object;)Z", ordinal = 0))
	private boolean afterburner$prefillIsDefault(boolean isDefault, @Local(argsOnly = true) LevelHeightAccessor protoChunk, @Local(name = "y") int y,
			@Local(name = "oldState") BlockState oldState) {
		return isDefault || SurfacePrefill.prefilledAt(protoChunk, y, oldState);
	}
}
