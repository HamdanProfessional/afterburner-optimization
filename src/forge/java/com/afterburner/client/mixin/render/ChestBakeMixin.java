package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.BakedChests;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.util.List;
import java.util.Map;

@Mixin(SectionCompiler.class)
public abstract class ChestBakeMixin {
	@Unique
	private static final String COMPILE = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;";

	@Unique
	private static final ThreadLocal<Object[]> afterburner$section = ThreadLocal.withInitial(() -> new Object[3]);

	@Shadow
	protected abstract BufferBuilder getOrBeginLayer(Map<RenderType, BufferBuilder> layers, SectionBufferBuilderPack builders, RenderType layer);

	@Inject(method = COMPILE, at = @At("HEAD"))
	private void afterburner$start(SectionPos pos, RenderChunkRegion region, VertexSorting sorting, SectionBufferBuilderPack builders,
			List<AddSectionGeometryEvent.AdditionalSectionRenderer> extra, CallbackInfoReturnable<SectionCompiler.Results> cir) {
		Object[] s = afterburner$section.get();
		s[0] = region;
		s[1] = builders;
		s[2] = null;
	}

	@ModifyExpressionValue(method = COMPILE, at = @At(value = "NEW", target = "it/unimi/dsi/fastutil/objects/Reference2ObjectArrayMap"))
	private Reference2ObjectArrayMap<?, ?> afterburner$layers(Reference2ObjectArrayMap<?, ?> layers) {
		afterburner$section.get()[2] = layers;
		return layers;
	}

	@Inject(method = COMPILE, at = @At("RETURN"))
	private void afterburner$end(SectionPos pos, RenderChunkRegion region, VertexSorting sorting, SectionBufferBuilderPack builders,
			List<AddSectionGeometryEvent.AdditionalSectionRenderer> extra, CallbackInfoReturnable<SectionCompiler.Results> cir) {
		Object[] s = afterburner$section.get();
		s[0] = s[1] = s[2] = null;
	}

	@SuppressWarnings("unchecked")
	@Inject(method = "handleBlockEntity", at = @At("HEAD"), cancellable = true)
	private void afterburner$bakeChest(SectionCompiler.Results results, BlockEntity be, CallbackInfo ci) {
		if (MixinFailures.failed(Features.BAKED_CHESTS)) return;
		Object[] s = afterburner$section.get();
		if (!(s[0] instanceof RenderChunkRegion region) || !(s[1] instanceof SectionBufferBuilderPack builders) || s[2] == null) return;
		Map<RenderType, BufferBuilder> layers = (Map<RenderType, BufferBuilder>) s[2];
		if (BakedChests.bake(be, region, () -> getOrBeginLayer(layers, builders, RenderType.cutout()))) ci.cancel();
	}
}
