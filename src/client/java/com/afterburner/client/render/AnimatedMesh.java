package com.afterburner.client.render;

import net.minecraft.client.renderer.texture.SpriteContents;
import org.jspecify.annotations.Nullable;

public interface AnimatedMesh {
	SpriteContents @Nullable [] afterburner$animated();

	void afterburner$setAnimated(SpriteContents @Nullable [] sprites);
}
