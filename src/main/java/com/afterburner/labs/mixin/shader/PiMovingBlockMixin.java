package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.IdPalette;
import com.afterburner.labs.shaderpack.game.MovingBlockId;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.feature.MovingBlockFeatureRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MovingBlockFeatureRenderer.class)
public class PiMovingBlockMixin {
	@Unique
	private int afterburner$field;

	@WrapOperation(method = "buildGroup", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"))
	private void afterburner$field(ModelBlockRenderer renderer, BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level,
			BlockPos pos, BlockState state, BlockStateModel model, long seed, Operation<Void> original) {
		this.afterburner$field = level instanceof MovingBlockId id ? id.afterburner$field() : 0;
		try {
			original.call(renderer, output, x, y, z, level, pos, state, model, seed);
		} finally {
			this.afterburner$field = 0;
		}
	}

	@Inject(method = "putBakedQuad", at = @At("HEAD"))
	private void afterburner$writeField(PoseStack poseStack, float x, float y, float z, BakedQuad quad, QuadInstance instance,
			ChunkSectionLayer layer, int outlineColor, CallbackInfo ci) {
		int field = this.afterburner$field;
		if (field == 0) return;
		for (int v = 0; v < 4; v++) instance.setLightCoords(v, IdPalette.lightWithField(instance.getLightCoords(v), field));
	}
}
