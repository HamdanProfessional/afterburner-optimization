package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacyRenderStateAccess;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class LegacyEntityRendererCaptureMixin {
    @Inject(method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
            at = @At("RETURN"), require = 0)
    private void afterburner$captureRenderState(final Entity entity, final float partialTick,
            final CallbackInfoReturnable<EntityRenderState> callback) {
        final EntityRenderState state = callback.getReturnValue();
        if (state instanceof final LegacyRenderStateAccess access) {
            access.afterburner$capture(entity, partialTick);
        }
    }
}
