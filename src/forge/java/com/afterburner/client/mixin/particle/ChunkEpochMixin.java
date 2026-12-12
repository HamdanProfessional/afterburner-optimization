package com.afterburner.client.mixin.particle;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.ParticleCulling;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.multiplayer.ClientChunkCache$Storage")
public class ChunkEpochMixin {
	@Inject(method = "replace(ILnet/minecraft/world/level/chunk/LevelChunk;)V", at = @At("HEAD"))
	private void afterburner$replaced(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) return;
		ParticleCulling.lightEpoch++;
	}

	@Inject(method = "replace(ILnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/chunk/LevelChunk;)Lnet/minecraft/world/level/chunk/LevelChunk;",
			at = @At("HEAD"))
	private void afterburner$dropped(CallbackInfoReturnable<?> cir) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) return;
		ParticleCulling.lightEpoch++;
	}
}
