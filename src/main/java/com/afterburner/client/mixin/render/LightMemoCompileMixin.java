package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.LightMemo;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SectionCompiler.class)
public class LightMemoCompileMixin {
	@Inject(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockModelLighter;enableCaching()V", shift = At.Shift.AFTER))
	private void afterburner$anchorLight(SectionPos sectionPos, RenderSectionRegion region, VertexSorting sorting, SectionBufferBuilderPack builders, java.util.List<?> additional,
			CallbackInfoReturnable<SectionCompiler.Results> cir) {
		if (MixinFailures.failed(Features.SMOOTH_LIGHT_CACHE)) return;
		((LightMemo) BlockModelLighterAccessor.afterburner$cache().get()).afterburner$anchor(sectionPos, region.getLightEngine());
	}
}
