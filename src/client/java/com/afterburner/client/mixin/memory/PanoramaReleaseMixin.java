package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
public class PanoramaReleaseMixin {
	@Unique private static final Identifier afterburner$PANORAMA = Identifier.withDefaultNamespace("textures/gui/title/background/panorama");
	@Unique private boolean afterburner$released;
	@Unique private int afterburner$idleFrames;

	@Shadow @Final private GuiRenderState renderState;

	@Inject(method = "render", at = @At("HEAD"))
	private void afterburner$manage(CallbackInfo ci) {
		if (MixinFailures.failed(Features.GPU_IDLE_MEMORY)) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getTextureManager() == null) return;
		if (this.renderState.panoramaRenderState != null) {
			this.afterburner$idleFrames = 0;
			if (this.afterburner$released) {
				mc.getTextureManager().registerAndLoad(afterburner$PANORAMA, new CubeMapTexture(afterburner$PANORAMA));
				this.afterburner$released = false;
			}
			return;
		}
		if (this.afterburner$released || mc.level == null || mc.gui.overlay() != null) {
			this.afterburner$idleFrames = 0;
			return;
		}
		if (++this.afterburner$idleFrames >= 120) {
			mc.getTextureManager().release(afterburner$PANORAMA);
			this.afterburner$released = true;
		}
	}
}
