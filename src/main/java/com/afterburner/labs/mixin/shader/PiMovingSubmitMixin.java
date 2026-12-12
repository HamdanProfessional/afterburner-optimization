package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.MovingBlockId;
import com.afterburner.labs.shaderpack.game.PackIds;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SubmitNodeCollection.class)
public class PiMovingSubmitMixin {
	@Inject(method = "submitMovingBlock", at = @At("HEAD"))
	private void afterburner$noteField(PoseStack poseStack, MovingBlockRenderState state, int outlineColor, CallbackInfo ci) {
		((MovingBlockId) state).afterburner$field(PackIds.mainField());
	}
}
