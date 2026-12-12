package com.afterburner.labs.mixin.shader;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	@Accessor("renderHand")
	boolean afterburner$renderHand();

	@Invoker("getFov")
	double afterburner$fov(Camera camera, float partialTick, boolean useFovSetting);

	@Invoker("bobHurt")
	void afterburner$bobHurt(PoseStack pose, float partialTick);

	@Invoker("bobView")
	void afterburner$bobView(PoseStack pose, float partialTick);
}
