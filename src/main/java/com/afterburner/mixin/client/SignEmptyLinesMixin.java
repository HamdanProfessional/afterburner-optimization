package com.afterburner.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySignRenderer;
import net.minecraft.util.text.ITextComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntitySignRenderer.class)
public abstract class SignEmptyLinesMixin {
	@WrapOperation(method = "render(Lnet/minecraft/tileentity/TileEntitySign;DDDFIF)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiUtilRenderComponents;splitText(Lnet/minecraft/util/text/ITextComponent;ILnet/minecraft/client/gui/FontRenderer;ZZ)Ljava/util/List;"))
	private List<ITextComponent> ab$skipEmpty(ITextComponent text, int width, FontRenderer font, boolean trim, boolean forceColor,
			Operation<List<ITextComponent>> original) {
		if (text.getUnformattedText().isEmpty()) return Collections.emptyList();
		return original.call(text, width, font, trim, forceColor);
	}
}
