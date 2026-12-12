package com.afterburner.mixin.client;

import net.minecraft.client.renderer.culling.ClippingHelperImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClippingHelperImpl.class)
public interface ClippingHelperAccessor {
	@Accessor("instance")
	static ClippingHelperImpl afterburner$current() {
		throw new AssertionError();
	}
}
