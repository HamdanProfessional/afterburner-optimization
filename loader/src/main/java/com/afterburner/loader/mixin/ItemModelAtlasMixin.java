package com.afterburner.loader.mixin;

import java.util.List;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CuboidItemModelWrapper.class)
abstract class ItemModelAtlasMixin {
    @Inject(method = "validateAtlasUsage(Ljava/util/List;)V", at = @At("HEAD"), cancellable = true)
    private static void afterburnerLoader$blocksAndItems(final List<BakedQuad> quads, final CallbackInfo ci) {
        boolean blocks = false;
        boolean items = false;
        for (final BakedQuad quad : quads) {
            final Identifier atlas = quad.materialInfo().sprite().atlasLocation();
            if (TextureAtlas.LOCATION_BLOCKS.equals(atlas)) {
                blocks = true;
            } else if (TextureAtlas.LOCATION_ITEMS.equals(atlas)) {
                items = true;
            } else {
                return;
            }
        }
        if (blocks && items) {
            ci.cancel();
        }
    }
}
