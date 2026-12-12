package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.TerrainExtras;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(SectionCompiler.class)
public class TerrainBlocksMixin {
	@ModifyExpressionValue(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState afterburner$noteBlock(BlockState state, @Local Map<ChunkSectionLayer, BufferBuilder> layers,
			@Share("afterburner$terrain") LocalRef<TerrainExtras.Recorder> recorder) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return state;
		if (!state.isAir()) {
			TerrainExtras.Recorder r = recorder.get();
			if (r == null) {
				r = TerrainExtras.Recorder.start();
				if (r == null) return state;
				recorder.set(r);
			}
			r.block(layers, state);
		}
		return state;
	}

	@WrapWithCondition(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/FluidRenderer;tesselate(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/client/renderer/block/FluidRenderer$Output;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V"))
	private boolean afterburner$noteFluid(FluidRenderer renderer, BlockAndTintGetter level, BlockPos pos, FluidRenderer.Output output, BlockState state,
			FluidState fluid, @Share("afterburner$terrain") LocalRef<TerrainExtras.Recorder> recorder) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return true;
		TerrainExtras.Recorder r = recorder.get();
		if (r != null) r.fluid(state, fluid);
		return true;
	}

	@ModifyExpressionValue(method = "compile", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getRenderShape()Lnet/minecraft/world/level/block/RenderShape;"))
	private RenderShape afterburner$afterFluid(RenderShape shape, @Share("afterburner$terrain") LocalRef<TerrainExtras.Recorder> recorder) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return shape;
		TerrainExtras.Recorder r = recorder.get();
		if (r != null) r.afterFluid();
		return shape;
	}

	@Inject(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;", at = @At("RETURN"))
	private void afterburner$keepRuns(SectionPos sectionPos, RenderSectionRegion region, VertexSorting sorting, SectionBufferBuilderPack builders, java.util.List<?> additional,
			CallbackInfoReturnable<SectionCompiler.Results> cir, @Share("afterburner$terrain") LocalRef<TerrainExtras.Recorder> recorder) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return;
		TerrainExtras.Recorder r = recorder.get();
		if (r == null) return;
		SectionCompiler.Results results = cir.getReturnValue();
		((TerrainExtras.Holder) (Object) results).afterburner$setBlockRuns(r.finish(results.renderedLayers));
	}
}
