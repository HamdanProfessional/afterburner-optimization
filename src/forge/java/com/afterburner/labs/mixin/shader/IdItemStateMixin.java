package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.ItemIdHolder;
import com.afterburner.labs.shaderpack.game.PackIds;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.class)
public class IdItemStateMixin implements ItemIdHolder {
	@Unique
	private int afterburner$itemField;

	@Override
	public int afterburner$itemField() {
		return afterburner$itemField;
	}

	@Override
	public void afterburner$setItemField(int field) {
		afterburner$itemField = field;
	}

	@Inject(method = "clear", at = @At("HEAD"))
	private void afterburner$clearItem(CallbackInfo ci) {
		afterburner$itemField = 0;
	}

	@WrapMethod(method = "submit")
	private void afterburner$itemId(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, int overlayCoords, int outlineColor,
			Operation<Void> original) {
		if (!PackIds.on()) {
			original.call(poseStack, collector, lightCoords, overlayCoords, outlineColor);
			return;
		}
		int saved = PackIds.enterItem(afterburner$itemField);
		try {
			original.call(poseStack, collector, lightCoords, overlayCoords, outlineColor);
		} finally {
			PackIds.leaveItem(saved);
		}
	}
}
