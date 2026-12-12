package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkPackets;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkAccess.class)
public abstract class SharedChunkUnsavedMixin {
	@Inject(method = "setUnsaved", at = @At("HEAD"))
	private void afterburner$changed(boolean unsaved, CallbackInfo ci) {
		if (MixinFailures.failed(Features.SHARED_CHUNK_PACKETS)) return;
		if (unsaved && (Object) this instanceof ChunkPackets.Shared shared) shared.afterburner$changed();
	}
}
