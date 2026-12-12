package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.EntityCulling;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
public class CullingExtractMixin {
	@Inject(method = "extract", at = @At("HEAD"))
	private void afterburner$startFrame(CallbackInfo ci) {
		if (MixinFailures.failed(Features.ENTITY_CULLING)) return;
		EntityCulling.startFrame();
	}

	@Inject(method = "extractVisibleEntities", at = @At("HEAD"))
	private void afterburner$entities(CallbackInfo ci) {
		if (MixinFailures.failed(Features.ENTITY_CULLING)) return;
		EntityCulling.phase(EntityCulling.ENTITIES);
	}

	@Inject(method = "extractVisibleBlockEntities", at = @At("HEAD"))
	private void afterburner$blockEntities(CallbackInfo ci) {
		if (MixinFailures.failed(Features.ENTITY_CULLING)) return;
		EntityCulling.phase(EntityCulling.BLOCK_ENTITIES);
	}

	@Inject(method = {"extractVisibleEntities", "extractVisibleBlockEntities"}, at = @At("RETURN"))
	private void afterburner$done(CallbackInfo ci) {
		if (MixinFailures.failed(Features.ENTITY_CULLING)) return;
		EntityCulling.phase(EntityCulling.NONE);
	}
}
