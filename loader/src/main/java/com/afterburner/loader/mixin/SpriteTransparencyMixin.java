package com.afterburner.loader.mixin;

import com.mojang.blaze3d.platform.Transparency;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteContents.class)
abstract class SpriteTransparencyMixin {
    @Shadow
    public abstract Transparency computeTransparency(float u0, float v0, float u1, float v1);

    @Inject(method = "computeTransparency(FFFF)Lcom/mojang/blaze3d/platform/Transparency;", at = @At("HEAD"), cancellable = true)
    private void afterburnerLoader$insideSprite(final float u0, final float v0, final float u1, final float v1,
            final CallbackInfoReturnable<Transparency> cir) {
        if (u0 < 0.0F || v0 < 0.0F || u1 > 1.0F || v1 > 1.0F) {
            cir.setReturnValue(computeTransparency(Mth.clamp(u0, 0.0F, 1.0F), Mth.clamp(v0, 0.0F, 1.0F),
                    Mth.clamp(u1, 0.0F, 1.0F), Mth.clamp(v1, 0.0F, 1.0F)));
        }
    }
}
