package com.afterburner.client.mixin.render;

import com.afterburner.client.render.CompactVertices;
import com.google.common.collect.ImmutableMap;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShaderManager.class)
public class CompactShaderCheckMixin {
	@Unique
	private static final Logger afterburner$LOGGER = LoggerFactory.getLogger("afterburner");
	@Unique
	private static final Identifier afterburner$VERTEX = Identifier.withDefaultNamespace("shaders/core/terrain.vsh");
	@Unique
	private static final Identifier afterburner$FRAGMENT = Identifier.withDefaultNamespace("shaders/core/terrain.fsh");
	@Unique
	private static boolean afterburner$replaced;

	@Inject(method = "loadConfigs", at = @At("HEAD"))
	private static void afterburner$start(ResourceManager manager, CallbackInfoReturnable<?> cir) {
		afterburner$replaced = false;
	}

	@Inject(method = "loadShader", at = @At("HEAD"))
	private static void afterburner$look(Identifier location, Resource resource, ShaderType type, ImmutableMap.Builder<?, String> output, CallbackInfo ci) {
		if ((location.equals(afterburner$VERTEX) || location.equals(afterburner$FRAGMENT)) && !"vanilla".equals(resource.sourcePackId())) {
			afterburner$LOGGER.info("[Afterburner] {} comes from {}: chunks keep vanilla's vertex format", location, resource.sourcePackId());
			afterburner$replaced = true;
		}
	}

	@Inject(method = "loadConfigs", at = @At("RETURN"))
	private static void afterburner$done(ResourceManager manager, CallbackInfoReturnable<?> cir) {
		CompactVertices.terrainShaderReplaced(afterburner$replaced);
	}
}
