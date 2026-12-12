package com.afterburner.client.mixin.memory;

import com.afterburner.client.render.LateShaders;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Mixin(RenderPipelines.class)
public class LazyShadersMixin {
	@Unique
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");

	@Shadow
	@Final
	private static Map<Identifier, RenderPipeline> OPTIONAL_PIPELINES_BY_LOCATION;

	@Unique
	private static final Set<String> DEBUG_ONLY = Set.of("pipeline/debug_points", "pipeline/debug_filled_box", "pipeline/debug_quads",
			"pipeline/debug_triangle_fan", "pipeline/tracy_blit");

	@Inject(method = "requiredPipelines", at = @At("RETURN"), cancellable = true)
	private static void afterburner$skipUnused(CallbackInfoReturnable<List<RenderPipeline>> cir) {
		if (MixinFailures.failed(Features.LAZY_SHADERS)) return;
		List<RenderPipeline> all = cir.getReturnValue();
		Minecraft mc = Minecraft.getInstance();
		boolean oit = mc == null || mc.options == null || mc.options.improvedTransparency().get();
		boolean multiDraw = afterburner$multiDrawUsed();
		LateShaders.leftOut(oit ? List.of() : all.stream().filter(p -> p.getShaderDefines().flags().contains("OIT")).toList());
		List<RenderPipeline> kept = all.stream().filter(p -> {
			Set<String> flags = p.getShaderDefines().flags();
			if (!oit && flags.contains("OIT")) return false;
			if (!multiDraw && flags.contains("MULTIDRAW_TERRAIN")) return false;
			return !DEBUG_ONLY.contains(p.getLocation().getPath());
		}).toList();
		int total = all.size() + OPTIONAL_PIPELINES_BY_LOCATION.size();
		LOGGER.info("Shaders: {} built up front, {} left until first use (of {})", kept.size(), total - kept.size(), total);
		cir.setReturnValue(kept);
	}

	@Inject(method = "optionalPipelines", at = @At("RETURN"), cancellable = true)
	private static void afterburner$skipOptional(CallbackInfoReturnable<List<RenderPipeline>> cir) {
		if (MixinFailures.failed(Features.LAZY_SHADERS)) return;
		cir.setReturnValue(List.of());
	}

	@Unique
	private static boolean afterburner$multiDrawUsed() {
		try {
			DeviceInfo info = RenderSystem.getDevice().getDeviceInfo();
			boolean knownIssues = !Boolean.getBoolean("afterburner.intelMultiDraw") && info.hintsAndWorkarounds().multiDrawIndirectHasKnownIssues();
			return info.limits().maxDrawIndirectDrawCount() > 0 && info.features().nonZeroFirstInstance() && !knownIssues;
		} catch (RuntimeException e) {
			return true;
		}
	}
}
