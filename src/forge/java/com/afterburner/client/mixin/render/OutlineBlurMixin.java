package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShaderManager.Configs.class)
public class OutlineBlurMixin {
	@Unique
	private static final Identifier afterburner$BLUR = Identifier.withDefaultNamespace("post/entity_outline_box_blur");
	@Unique
	private static final String afterburner$RADIUS = "float radius = 2.0;";

	@Inject(method = "getShader", at = @At("RETURN"), cancellable = true)
	private void afterburner$halfRadius(Identifier id, ShaderType type, CallbackInfoReturnable<String> cir) {
		if (type != ShaderType.FRAGMENT || !id.equals(afterburner$BLUR)) return;
		if (MixinFailures.failed(Features.HALF_OUTLINE) || Addons.shaderPackActive()) return;
		String source = cir.getReturnValue();
		if (source != null && source.contains(afterburner$RADIUS)) cir.setReturnValue(source.replace(afterburner$RADIUS, "float radius = 1.0;"));
	}
}
