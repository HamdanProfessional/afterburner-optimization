package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.TerrainShaderText;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShaderManager.Configs.class)
public class VertexFogMixin {
	@Inject(method = "getShader", at = @At("RETURN"), cancellable = true)
	private void afterburner$fogPerCorner(Identifier id, ShaderType type, CallbackInfoReturnable<String> cir) {
		if (TerrainShaderText.looking() || MixinFailures.failed(Features.VERTEX_FOG)) return;
		String source = cir.getReturnValue();
		String patched = TerrainShaderText.fogPerVertex((ShaderSource) (Object) this, id, type, source);
		if (patched != source) cir.setReturnValue(patched);
	}
}
