package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacyRenderStateAccess;

import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntityRenderDispatcher.class)
abstract class LegacyBlockEntityCaptureMixin {
    @Inject(method = "tryExtractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;F"
            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;Z)"
            + "Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;",
            at = @At("RETURN"), require = 0)
    private void afterburner$captureRenderState(final BlockEntity blockEntity, final float partialTick,
            final ModelFeatureRenderer.CrumblingOverlay overlay, final boolean offscreen,
            final CallbackInfoReturnable<BlockEntityRenderState> callback) {
        final BlockEntityRenderState state = callback.getReturnValue();
        if (state instanceof final LegacyRenderStateAccess access) {
            access.afterburner$capture(blockEntity, partialTick);
        }
    }
}
