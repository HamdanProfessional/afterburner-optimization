package com.afterburner.client.mixin.render;

import net.minecraft.client.renderer.block.ModelBlockRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ModelBlockRenderer.class)
public interface ModelBlockRendererAccessor {
	@Accessor("CACHE")
	static ThreadLocal<?> afterburner$cache() {
		throw new AssertionError();
	}
}
