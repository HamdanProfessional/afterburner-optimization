package com.afterburner.labs.mixin.shader;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
	@Accessor("viewArea")
	ViewArea afterburner$viewArea();

	@Invoker("initTransparency")
	void afterburner$initTransparency();

	@Invoker("shouldShowEntityOutlines")
	boolean afterburner$showsEntityOutlines();
}
