package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ShaderSource.CachedIncludeSource.class)
public class FilteringShortcutMixin {
	@ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
	private static String afterburner$fewerReads(String source, Identifier id) {
		if (MixinFailures.failed(Features.FAST_FILTERING)) return source;
		if (!id.getPath().equals("texture_sampling.glsl") || !id.getNamespace().equals("minecraft")) return source;
		String blend = "float blendFactor = smoothstep(transitionStart, transitionEnd, maxTexelSize);";
		String nearest = "vec4 nearestColor = sampleNearest(source, uv, pixelSize, du, dv, texelScreenSize);";
		String readLow = "rgssColorLow += textureLod(source, sampleUV, mipLevelLow);";
		String readHigh = "rgssColorHigh += textureLod(source, sampleUV, mipLevelHigh);";
		String mix = "vec4 rgssColor = mix(rgssColorLow, rgssColorHigh, mipBlend);";
		for (String part : new String[] {blend, nearest, readLow, readHigh, mix}) {
			if (!source.contains(part)) return source;
		}
		return source
				.replace(blend, blend + " if (blendFactor <= 0.0) return sampleNearest(source, uv, pixelSize, du, dv, texelScreenSize);")
				.replace(readLow, "rgssColorLow += textureLod(source, sampleUV, mipLevelExact);")
				.replace(readHigh, "")
				.replace(mix, "vec4 rgssColor = rgssColorLow;")
				.replace(nearest, "if (blendFactor >= 1.0) return rgssColor; " + nearest);
	}
}
