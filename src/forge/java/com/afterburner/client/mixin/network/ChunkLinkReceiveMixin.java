package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.ChunkLinkClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ClientCommonPacketListener;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ChunkLinkReceiveMixin {
	@Shadow
	protected Minecraft minecraft;

	@Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/ClientboundCustomPayloadPacket;)V", at = @At("HEAD"), cancellable = true)
	private void afterburner$chunkLink(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (!(packet.payload() instanceof ChunkLinkClient.Incoming message)) return;
		PacketUtils.ensureRunningOnSameThread(packet, (ClientCommonPacketListener) (Object) this, this.minecraft);
		ChunkLinkClient.received(this.minecraft, message);
		ci.cancel();
	}
}
