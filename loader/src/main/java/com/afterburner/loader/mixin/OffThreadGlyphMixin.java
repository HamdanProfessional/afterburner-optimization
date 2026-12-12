package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.MetricsOnlyGlyph;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.gui.font.FontSet$DelayedBake")
abstract class OffThreadGlyphMixin {
    @Shadow
    @Final
    private UnbakedGlyph unbaked;

    @Shadow
    private BakedGlyph baked;

    @Inject(method = "get()Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;", at = @At("HEAD"), cancellable = true)
    private void afterburnerLoader$metricsOffRenderThread(final CallbackInfoReturnable<BakedGlyph> cir) {
        if (this.baked == null && !RenderSystem.isOnRenderThread()) {
            cir.setReturnValue(new MetricsOnlyGlyph(this.unbaked.info()));
        }
    }
}
