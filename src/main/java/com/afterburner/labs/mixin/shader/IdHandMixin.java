package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackIds;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GameRenderer.class)
public class IdHandMixin {
	@WrapMethod(method = "renderItemInHand")
	private void afterburner$handIds(CameraRenderState cameraState, PlayerRenderState playerState, GpuTextureView depthTextureView,
			Operation<Void> original) {
		PackIds.hand(true);
		try {
			original.call(cameraState, playerState, depthTextureView);
		} finally {
			PackIds.hand(false);
		}
	}
}
