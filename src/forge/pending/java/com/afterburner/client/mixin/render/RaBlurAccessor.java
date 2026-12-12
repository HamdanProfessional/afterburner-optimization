package com.afterburner.client.mixin.render;

import net.minecraft.client.gui.render.state.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiRenderState.class)
public interface RaBlurAccessor {
	@Accessor("firstStratumAfterBlur")
	int afterburner$firstStratumAfterBlur();
}
