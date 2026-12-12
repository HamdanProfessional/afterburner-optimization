package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Set;

@Mixin(RenderPipelines.class)
public class LazyShadersMixin {
	@Unique
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");

	@Unique
	private static final Set<String> DEBUG_ONLY = Set.of("pipeline/wireframe", "pipeline/debug_points", "pipeline/debug_filled_box",
			"pipeline/debug_quads", "pipeline/debug_triangle_fan", "pipeline/tracy_blit");

	@Inject(method = "getStaticPipelines", at = @At("RETURN"), cancellable = true)
	private static void afterburner$skipUnused(CallbackInfoReturnable<List<RenderPipeline>> cir) {
		if (MixinFailures.failed(Features.LAZY_SHADERS)) return;
		List<RenderPipeline> all = cir.getReturnValue();
		List<RenderPipeline> kept = all.stream().filter(p -> !DEBUG_ONLY.contains(p.getLocation().getPath())).toList();
		LOGGER.info("Shaders: {} built up front, {} left until first use (of {})", kept.size(), all.size() - kept.size(), all.size());
		cir.setReturnValue(kept);
	}
}
