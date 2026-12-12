package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.TerrainExtras;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.List;

@Mixin(SectionCompiler.class)
public class TerrainBlocksMixin {
	@ModifyExpressionValue(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState afterburner$noteBlock(BlockState state, @Local(ordinal = 0) Map<RenderType, BufferBuilder> layers,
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

	@WrapOperation(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;renderLiquid(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V"))
	private void afterburner$noteFluid(BlockRenderDispatcher renderer, BlockPos pos, BlockAndTintGetter level, VertexConsumer output, BlockState state,
			FluidState fluid, Operation<Void> original, @Local(ordinal = 0) Map<RenderType, BufferBuilder> layers,
			@Share("afterburner$terrain") LocalRef<TerrainExtras.Recorder> recorder) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) { original.call(renderer, pos, level, output, state, fluid); return; }
		TerrainExtras.Recorder r = recorder.get();
		if (r != null) r.fluid(layers, fluid);
		original.call(renderer, pos, level, output, state, fluid);
		if (r != null) r.block(layers, state);
	}

	@Inject(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;", at = @At("RETURN"))
	private void afterburner$keepRuns(SectionPos sectionPos, RenderChunkRegion region, VertexSorting sorting, SectionBufferBuilderPack builders,
			List<?> additional, CallbackInfoReturnable<SectionCompiler.Results> cir, @Share("afterburner$terrain") LocalRef<TerrainExtras.Recorder> recorder) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return;
		TerrainExtras.Recorder r = recorder.get();
		if (r != null) r.finish(cir.getReturnValue().renderedLayers);
	}
}
