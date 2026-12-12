package com.afterburner.mixin.worldgen;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MaterialSystem.class)
public abstract class WcSameBlockMixin {
	@WrapWithCondition(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/BlockColumn;setBlock(ILnet/minecraft/world/level/block/state/BlockState;)V"))
	private boolean afterburner$changesBlock(BlockColumn column, int blockY, BlockState state, @Local(name = "old") BlockState old) {
		return state != old;
	}
}
