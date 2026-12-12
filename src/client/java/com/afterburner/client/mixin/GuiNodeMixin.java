package com.afterburner.client.mixin;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.gui.GuiCoverage;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;

@Mixin(targets = "net.minecraft.client.gui.render.state.GuiRenderState$Node")
public abstract class GuiNodeMixin {
	@ModifyExpressionValue(method = {"submitItem", "submitText", "submitPicturesInPictureState", "submitGuiElement"},
			at = @At(value = "NEW", target = "()Ljava/util/ArrayList;"))
	private ArrayList<?> afterburner$covered(ArrayList<?> original) {
		if (MixinFailures.failed(Features.FAST_GUI)) return original;
		return new GuiCoverage<>();
	}
}
