package com.afterburner.client.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.network.ChunkLinkClient;
import com.afterburner.network.ChunkLink;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ChunkLinkReceiveMixin {
	@Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/ClientboundCustomPayloadPacket;)V", at = @At("HEAD"), cancellable = true)
	private void afterburner$chunk(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (packet.payload() instanceof ChunkLink.Message message && ChunkLink.isIncoming(message.id())) {
			ChunkLinkClient.incoming(message);
			ci.cancel();
		}
	}
}
