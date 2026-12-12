package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.ChunkLinkClient;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NetworkRegistry.class)
public abstract class ChunkLinkFrameCodecMixin {
	private static final int MOST = 1048576;

	@Inject(method = "getCodec", at = @At("HEAD"), cancellable = true)
	private static void afterburner$frame(Identifier id, ConnectionProtocol protocol, PacketFlow flow,
			CallbackInfoReturnable<StreamCodec<? super FriendlyByteBuf, ? extends CustomPacketPayload>> cir) {
		if (flow != PacketFlow.CLIENTBOUND || protocol != ConnectionProtocol.PLAY) return;
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (ChunkLinkClient.isFrame(id)) cir.setReturnValue(ChunkLinkClient.codec(id, MOST));
	}
}
