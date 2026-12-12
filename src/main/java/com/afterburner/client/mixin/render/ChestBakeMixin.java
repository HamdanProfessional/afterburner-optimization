package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.BakedChests;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;

@Mixin(SectionCompiler.class)
public abstract class ChestBakeMixin {
	@Shadow
	protected abstract BufferBuilder getOrBeginLayer(Map<ChunkSectionLayer, BufferBuilder> layers, SectionBufferBuilderPack builders, ChunkSectionLayer layer);

	@WrapOperation(method = "compile", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionCompiler;handleBlockEntity(Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"))
	private void afterburner$bakeChest(SectionCompiler self, SectionCompiler.Results results, BlockEntity be, Operation<Void> original,
			@Local(argsOnly = true) RenderSectionRegion region, @Local(argsOnly = true) SectionBufferBuilderPack builders,
			@Local Map<ChunkSectionLayer, BufferBuilder> layers) {
		if (MixinFailures.failed(Features.BAKED_CHESTS) || !BakedChests.bake(be, region, () -> getOrBeginLayer(layers, builders, ChunkSectionLayer.CUTOUT)))
			original.call(self, results, be);
	}
}
