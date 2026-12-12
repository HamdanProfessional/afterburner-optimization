package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackToggles;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SkyRenderer.class)
public class ToggleSkyMixin {
	@WrapMethod(method = "renderSun")
	private void afterburner$sun(RenderPass renderPass, float rainBrightness, PoseStack poseStack, Operation<Void> original) {
		if (PackToggles.of(Shaderpacks.loaded()).sun()) original.call(renderPass, rainBrightness, poseStack);
	}

	@WrapMethod(method = "renderMoon")
	private void afterburner$moon(RenderPass renderPass, MoonPhase moonPhase, float rainBrightness, PoseStack poseStack, Operation<Void> original) {
		if (PackToggles.of(Shaderpacks.loaded()).moon()) original.call(renderPass, moonPhase, rainBrightness, poseStack);
	}

	@WrapMethod(method = "renderStars")
	private void afterburner$stars(RenderPass renderPass, float starBrightness, PoseStack poseStack, Operation<Void> original) {
		if (PackToggles.of(Shaderpacks.loaded()).stars()) original.call(renderPass, starBrightness, poseStack);
	}
}
