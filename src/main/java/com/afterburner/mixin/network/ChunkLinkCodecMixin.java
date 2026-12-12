package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DiscardedPayload.class)
public abstract class ChunkLinkCodecMixin {
	@SuppressWarnings("rawtypes")
	@Inject(method = "codec", at = @At("HEAD"), cancellable = true)
	private static void afterburner$message(Identifier id, int max, CallbackInfoReturnable<StreamCodec> cir) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (ChunkLink.isMessage(id)) cir.setReturnValue(ChunkLink.codec(id));
	}
}
