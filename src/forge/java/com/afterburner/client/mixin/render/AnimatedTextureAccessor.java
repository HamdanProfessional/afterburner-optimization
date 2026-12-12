package com.afterburner.client.mixin.render;

import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SpriteContents.AnimatedTexture.class)
public interface AnimatedTextureAccessor {
	@Accessor("frameRowSize")
	int afterburner$rowSize();

	@Accessor("interpolateFrames")
	boolean afterburner$interpolates();
}
