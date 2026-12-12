package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.BiomeMemo;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import java.util.List;

@Mixin(SectionCompiler.class)
public class BiomeMemoCompileMixin {
	@WrapMethod(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;")
	private SectionCompiler.Results afterburner$rememberBiomes(SectionPos sectionPos, RenderSectionRegion region, VertexSorting sorting,
			SectionBufferBuilderPack builders, List<?> additional, Operation<SectionCompiler.Results> original) {
		if (MixinFailures.failed(Features.FAST_BIOME_BLEND)) return original.call(sectionPos, region, sorting, builders, additional);
		BiomeMemo.begin(sectionPos);
		try {
			return original.call(sectionPos, region, sorting, builders, additional);
		} finally {
			BiomeMemo.end();
		}
	}
}
