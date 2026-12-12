package com.afterburner.client.mixin.render;

import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FogRenderer.class)
public interface ReFogRendererAccessor {
	@Accessor("fogEnabled")
	static boolean afterburner$fogEnabled() {
		throw new AssertionError();
	}
}
