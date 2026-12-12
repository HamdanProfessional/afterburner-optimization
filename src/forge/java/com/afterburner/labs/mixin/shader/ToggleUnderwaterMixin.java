package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackToggles;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ScreenEffectRenderer.class)
public class ToggleUnderwaterMixin {
	@WrapMethod(method = "submitWater")
	private static void afterburner$underwater(PlayerRenderState.WaterOverlay overlay, PoseStack poseStack, SubmitNodeCollector collector,
			Operation<Void> original) {
		if (PackToggles.of(Shaderpacks.loaded()).underwaterOverlay()) original.call(overlay, poseStack, collector);
	}
}
