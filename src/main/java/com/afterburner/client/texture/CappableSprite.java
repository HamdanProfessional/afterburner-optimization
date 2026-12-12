package com.afterburner.client.texture;

import net.minecraft.client.renderer.texture.SpriteContents;
import org.jspecify.annotations.Nullable;

public interface CappableSprite {
	@Nullable SpriteContents afterburner$capped(int cap);
}
