package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.ChunkLinkClient;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ForgeHooks.class)
public abstract class ChunkLinkClientCodecMixin {
	@SuppressWarnings("rawtypes")
	@Inject(method = "getCustomPayloadCodec", at = @At("HEAD"), cancellable = true, remap = false)
	private static void afterburner$incoming(ResourceLocation id, int max, CallbackInfoReturnable<StreamCodec> cir) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (ChunkLinkClient.isIncoming(id)) cir.setReturnValue(ChunkLinkClient.Incoming.codec(id, Math.min(max, 1 << 20)));
	}
}
