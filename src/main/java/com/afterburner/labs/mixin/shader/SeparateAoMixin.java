package com.afterburner.labs.mixin.shader;

import com.afterburner.client.render.TerrainExtras;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockModelLighter.class)
public class SeparateAoMixin {
	@Inject(method = "prepareQuadAmbientOcclusion", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/QuadInstance;scaleColor(F)V"))
	private void afterburner$occlusionToAlpha(BlockAndTintGetter level, BlockState state, BlockPos centerPosition, BakedQuad quad, QuadInstance out,
			CallbackInfo ci) {
		if (!TerrainExtras.separateAo()) return;
		for (int i = 0; i < 4; i++) out.setColor(i, (out.getColor(i) & 0xFF) << 24 | 0x00FFFFFF);
	}
}
