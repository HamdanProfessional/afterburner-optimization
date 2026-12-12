package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.ChunkLinkClient;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NetworkRegistry.class)
public abstract class ChunkLinkClientCodecMixin {
	@SuppressWarnings("rawtypes")
	@Inject(method = "getCodec", at = @At("HEAD"), cancellable = true, remap = false)
	private static void afterburner$incoming(ResourceLocation id, ConnectionProtocol protocol, PacketFlow flow, CallbackInfoReturnable<StreamCodec> cir) {
		if (flow != PacketFlow.CLIENTBOUND || protocol != ConnectionProtocol.PLAY) return;
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (ChunkLinkClient.isIncoming(id)) cir.setReturnValue(ChunkLinkClient.Incoming.codec(id, 1 << 20));
	}
}
