package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.TerrainShaderText;
import com.mojang.blaze3d.shaders.ShaderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$CompilationCache")
public abstract class VertexFogMixin {
	@Shadow
	public abstract String getShaderSource(Identifier id, ShaderType type);

	@Inject(method = "getShaderSource", at = @At("RETURN"), cancellable = true)
	private void afterburner$fogPerCorner(Identifier id, ShaderType type, CallbackInfoReturnable<String> cir) {
		if (TerrainShaderText.looking() || MixinFailures.failed(Features.VERTEX_FOG)) return;
		String source = cir.getReturnValue();
		String patched = TerrainShaderText.fogPerVertex(this::getShaderSource, id, type, source);
		if (patched != source) cir.setReturnValue(patched);
	}
}
